package com.terapia.api.ia;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Cliente HTTP da Claude API (Anthropic).
 *
 * Decisoes de seguranca e custo:
 * - A chave existe apenas aqui, vinda de variavel de ambiente. Nenhum
 *   endpoint devolve a chave, e o frontend nunca fala com a Anthropic.
 * - Timeout curto e com orcamento total: a terapeuta nao pode ficar presa numa
 *   tela esperando, e a repeticao nao pode dobrar essa espera.
 * - No maximo uma repeticao, e so para falha transitoria (rede, timeout, 5xx).
 *   Erro de cliente (4xx) e rate limit (429) nao sao repetidos — ver
 *   deveRepetir(). Repetir esses casos so multiplicaria custo e, no 429,
 *   pioraria o proprio limite.
 * - O conteudo do prompt e da resposta nunca vai para log. Falhas registram
 *   a causa tecnica, nunca o texto clinico.
 * - max_tokens limitado: contem o custo por chamada.
 */
@Component
@ConditionalOnProperty(name = "ia.provedor", havingValue = "anthropic", matchIfMissing = true)
public class ClaudeClient implements IAProvider {

    private static final Logger log = LoggerFactory.getLogger(ClaudeClient.class);
    private static final String VERSAO_API = "2023-06-01";

    /**
     * Teto do texto aceito do provedor. max_tokens ja limita na origem; este
     * e o cinto de seguranca do nosso lado, para o caso de a resposta vir
     * maior do que o combinado. 200 mil caracteres e muitas vezes o maior
     * plano plausivel e ainda impede que algo de megabytes chegue ao
     * navegador da terapeuta.
     */
    private static final int MAX_CARACTERES_RESPOSTA = 200_000;

    /** Janela em que uma falha recente ainda marca a IA como degradada. */
    private static final long JANELA_DEGRADACAO_MS = 5 * 60 * 1000L;

    private final RestClient restClient;
    private final String apiKey;
    private final String modelo;
    private final int maxTokens;
    private final long orcamentoTotalMs;

    /** Instante da ultima falha, para o healthcheck. Volatile: lido por outra thread. */
    private volatile long ultimaFalhaMs = 0L;

    public ClaudeClient(
            @Value("${ia.api-key:}") String apiKey,
            @Value("${ia.base-url:https://api.anthropic.com}") String baseUrl,
            @Value("${ia.modelo:claude-sonnet-5}") String modelo,
            @Value("${ia.max-tokens:700}") int maxTokens,
            @Value("${ia.timeout-segundos:30}") int timeoutSegundos) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.modelo = modelo;
        this.maxTokens = maxTokens;

        // Orcamento total da operacao, nao de cada tentativa. A politica de
        // repeticao respeita este teto: antes, um provedor travado custava
        // timeout x 2 (30s viravam 60s de tela parada para a terapeuta).
        this.orcamentoTotalMs = timeoutSegundos * 1000L;

        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory();
        factory.setReadTimeout(Duration.ofSeconds(timeoutSegundos));

        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(factory)
                .build();
    }

    public boolean configurado() {
        return !apiKey.isBlank();
    }

    public String getModelo() {
        return modelo;
    }

    /**
     * Envia o prompt e devolve o texto da resposta. Qualquer falha vira
     * IaIndisponivelException — quem chama nunca precisa tratar HTTP.
     */
    public String completar(String instrucaoSistema, String prompt) {
        return completar(instrucaoSistema, prompt, maxTokens);
    }

    /**
     * Variante com teto proprio de tokens: a sugestao estruturada de plano e
     * bem mais longa que a de tecnicas e seria truncada no meio do JSON pelo
     * teto padrao.
     */
    public String completar(String instrucaoSistema, String prompt, int tetoDeTokens) {
        if (!configurado()) {
            throw new IaIndisponivelException(
                    "A assistência por IA não está configurada neste ambiente.");
        }

        Map<String, Object> corpo = Map.of(
                "model", modelo,
                "max_tokens", tetoDeTokens,
                "system", instrucaoSistema,
                "messages", List.of(Map.of("role", "user", "content", prompt)));

        long inicio = System.currentTimeMillis();
        try {
            return extrairTexto(chamar(corpo));
        } catch (RestClientException e) {
            registrarFalha();
            if (!deveRepetir(e, inicio)) {
                throw traduzir(e);
            }
            log.warn("Falha transitoria na IA, repetindo uma vez: {}", e.getClass().getSimpleName());
            try {
                return extrairTexto(chamar(corpo));
            } catch (RestClientException e2) {
                registrarFalha();
                log.warn("IA indisponivel apos nova tentativa: {}", e2.getClass().getSimpleName());
                throw traduzir(e2);
            }
        }
    }

    /**
     * Politica de repeticao. No maximo UMA repeticao, e so quando ela tem
     * chance de mudar o resultado e ainda cabe no orcamento de tempo.
     *
     *   4xx (400, 401, 403, 404) — nao repete. Requisicao malformada ou chave
     *       invalida nao melhoram na segunda tentativa; repetir so dobra custo.
     *   429 — nao repete. Repetir um rate limit imediatamente e exatamente o
     *       que o provedor esta pedindo para nao fazer. Sem backoff que honre
     *       Retry-After, a repeticao piora a situacao.
     *   5xx — repete uma vez. Erro do lado do provedor costuma ser transitorio.
     *   rede/timeout — repete uma vez, se sobrou orcamento.
     *
     * O corte por orcamento e o que impede o timeout de dobrar: se a primeira
     * tentativa ja consumiu o tempo todo, nao existe segunda.
     */
    private boolean deveRepetir(RestClientException e, long inicio) {
        if (e instanceof HttpClientErrorException) {
            return false;
        }
        long decorrido = System.currentTimeMillis() - inicio;
        if (decorrido >= orcamentoTotalMs) {
            log.warn("Sem orcamento para repetir a chamada da IA ({}ms de {}ms).",
                    decorrido, orcamentoTotalMs);
            return false;
        }
        return true;
    }

    private IaIndisponivelException traduzir(RestClientException e) {
        if (e instanceof HttpClientErrorException.TooManyRequests) {
            return new IaIndisponivelException(
                    "A IA atingiu o limite de uso agora há pouco. Escreva o registro "
                    + "manualmente e tente a sugestão em alguns minutos.");
        }
        return new IaIndisponivelException(
                "Não foi possível falar com a IA agora. Escreva o registro manualmente "
                + "e tente a sugestão mais tarde.");
    }

    private void registrarFalha() {
        ultimaFalhaMs = System.currentTimeMillis();
    }

    /** Houve falha recente o bastante para o healthcheck reportar degradacao. */
    public boolean degradado() {
        return configurado() && (System.currentTimeMillis() - ultimaFalhaMs) < JANELA_DEGRADACAO_MS;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> chamar(Map<String, Object> corpo) {
        return restClient.post()
                .uri("/v1/messages")
                .header("x-api-key", apiKey)
                .header("anthropic-version", VERSAO_API)
                .contentType(MediaType.APPLICATION_JSON)
                .body(corpo)
                .retrieve()
                .body(Map.class);
    }

    @SuppressWarnings("unchecked")
    private String extrairTexto(Map<String, Object> resposta) {
        if (resposta == null) {
            throw new IaIndisponivelException("A IA devolveu uma resposta vazia. Tente novamente.");
        }
        Object content = resposta.get("content");
        if (!(content instanceof List<?> blocos) || blocos.isEmpty()) {
            throw new IaIndisponivelException("A IA devolveu uma resposta em formato inesperado.");
        }
        StringBuilder texto = new StringBuilder();
        for (Object bloco : blocos) {
            if (bloco instanceof Map<?, ?> mapa && "text".equals(mapa.get("type"))) {
                texto.append(String.valueOf(mapa.get("text")));
            }
        }
        String resultado = texto.toString().trim();
        if (resultado.isEmpty()) {
            throw new IaIndisponivelException("A IA não produziu texto para esta solicitação.");
        }
        if (resultado.length() > MAX_CARACTERES_RESPOSTA) {
            // Nao trunca: uma sugestao de plano truncada vira JSON invalido, e
            // um texto cortado no meio e pior que nenhum texto.
            log.warn("Resposta da IA acima do teto ({} caracteres) — descartada.", resultado.length());
            throw new IaIndisponivelException(
                    "A IA devolveu uma resposta longa demais. Tente novamente ou "
                    + "escreva o registro manualmente.");
        }
        return resultado;
    }
}
