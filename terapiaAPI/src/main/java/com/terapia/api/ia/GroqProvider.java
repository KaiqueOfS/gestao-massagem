package com.terapia.api.ia;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.LinkedHashMap;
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
 * Provedor Groq, pela API OpenAI-compativel.
 *
 * Decisoes que vieram da PoC, nao de preferencia:
 *
 * - gpt-oss-120b como padrao. O 20b e mais rapido, mas a PoC registrou
 *   ressalvas clinicas nele; velocidade nao compensa sugestao pior para
 *   quem vai revisar o texto. Sobrescrevivel por GROQ_MODEL.
 *
 * - reasoning_effort = low, sempre e explicitamente. Sao modelos de
 *   raciocinio: sem este parametro o comportamento padrao varia, gasta
 *   tokens do orcamento em raciocinio interno e pode truncar a resposta
 *   util. "Ausente" nao e uma opcao aceitavel aqui.
 *
 * - Formato imposto por json_schema strict no plano. O provedor garante a
 *   forma por constrained decoding, em vez de o parser ter que adivinhar.
 *
 * Seguranca e custo seguem as mesmas regras do provedor Anthropic:
 * - A chave existe apenas aqui, vinda de variavel de ambiente. Nenhum
 *   endpoint devolve a chave e o frontend nunca fala com o Groq.
 * - No maximo uma repeticao, so para falha transitoria (rede, timeout, 5xx).
 *   4xx e 429 nao repetem — o free tier e limitado e repetir um 429 piora o
 *   proprio limite.
 * - Orcamento total de tempo: a repeticao nao pode dobrar a espera.
 * - Prompt e resposta nunca vao para log.
 */
@Component
@ConditionalOnProperty(name = "ia.provedor", havingValue = "groq")
public class GroqProvider implements IAProvider {

    private static final Logger log = LoggerFactory.getLogger(GroqProvider.class);

    /** Mesmo teto do provedor Anthropic: nada de megabytes chegando ao navegador. */
    private static final int MAX_CARACTERES_RESPOSTA = 200_000;

    private static final long JANELA_DEGRADACAO_MS = 5 * 60 * 1000L;

    /** Modelos de raciocinio: sem isto explicito, o esforco padrao varia entre versoes. */
    private static final String ESFORCO_DE_RACIOCINIO = "low";

    private final RestClient restClient;
    private final String apiKey;
    private final String modelo;
    private final int maxTokens;
    private final long orcamentoTotalMs;

    private volatile long ultimaFalhaMs = 0L;

    public GroqProvider(
            @Value("${ia.groq.api-key:}") String apiKey,
            @Value("${ia.groq.base-url:https://api.groq.com/openai/v1}") String baseUrl,
            @Value("${ia.groq.modelo:openai/gpt-oss-120b}") String modelo,
            @Value("${ia.max-tokens:700}") int maxTokens,
            @Value("${ia.timeout-segundos:30}") int timeoutSegundos) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.modelo = modelo;
        this.maxTokens = maxTokens;
        this.orcamentoTotalMs = timeoutSegundos * 1000L;

        // O connect timeout vive no HttpClient; o read timeout, na factory.
        // Separar os dois evita ficar pendurado num DNS ou num TCP que nao
        // completa, caso em que nao ha resposta para ler.
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(Math.min(10, timeoutSegundos)))
                .build();

        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofSeconds(timeoutSegundos));

        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(factory)
                .build();
    }

    @Override
    public boolean configurado() {
        return !apiKey.isBlank();
    }

    @Override
    public String getModelo() {
        return modelo;
    }

    @Override
    public boolean degradado() {
        return configurado() && (System.currentTimeMillis() - ultimaFalhaMs) < JANELA_DEGRADACAO_MS;
    }

    @Override
    public String completar(String instrucaoSistema, String prompt, int tetoDeTokens) {
        return executar(montarCorpo(instrucaoSistema, prompt, tetoDeTokens, null));
    }

    @Override
    public String completarEstruturado(String instrucaoSistema, String prompt,
            int tetoDeTokens, Map<String, Object> esquema) {
        return executar(montarCorpo(instrucaoSistema, prompt, tetoDeTokens, esquema));
    }

    // ------------------------------------------------------------------ corpo

    /**
     * Forma OpenAI-compativel: a instrucao de sistema e a primeira mensagem,
     * nao um campo separado como na Anthropic.
     */
    private Map<String, Object> montarCorpo(String instrucaoSistema, String prompt,
            int tetoDeTokens, Map<String, Object> esquema) {
        Map<String, Object> corpo = new LinkedHashMap<>();
        corpo.put("model", modelo);
        corpo.put("max_completion_tokens", tetoDeTokens);
        corpo.put("reasoning_effort", ESFORCO_DE_RACIOCINIO);
        corpo.put("messages", List.of(
                Map.of("role", "system", "content", instrucaoSistema),
                Map.of("role", "user", "content", prompt)));

        if (esquema != null) {
            corpo.put("response_format", Map.of(
                    "type", "json_schema",
                    "json_schema", Map.of(
                            "name", "plano_terapeutico",
                            "strict", true,
                            "schema", esquema)));
        }
        return corpo;
    }

    // --------------------------------------------------------------- execucao

    private String executar(Map<String, Object> corpo) {
        if (!configurado()) {
            throw new IaIndisponivelException(
                    "A assistência por IA não está configurada neste ambiente.");
        }

        long inicio = System.currentTimeMillis();
        try {
            return extrairTexto(chamar(corpo));
        } catch (RestClientException e) {
            registrarFalha();
            if (!deveRepetir(e, inicio)) {
                throw traduzir(e);
            }
            log.warn("Falha transitoria no Groq, repetindo uma vez: {}", e.getClass().getSimpleName());
            try {
                return extrairTexto(chamar(corpo));
            } catch (RestClientException e2) {
                registrarFalha();
                log.warn("Groq indisponivel apos nova tentativa: {}", e2.getClass().getSimpleName());
                throw traduzir(e2);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> chamar(Map<String, Object> corpo) {
        return restClient.post()
                .uri("/chat/completions")
                .header("Authorization", "Bearer " + apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(corpo)
                .retrieve()
                .body(Map.class);
    }

    /**
     * Resposta OpenAI-compativel: choices[0].message.content.
     *
     * Diferente da Anthropic, que devolve content[] como lista de blocos.
     * Esta e a unica diferenca de leitura entre os dois provedores.
     */
    @SuppressWarnings("unchecked")
    private String extrairTexto(Map<String, Object> resposta) {
        if (resposta == null) {
            throw new IaIndisponivelException("A IA devolveu uma resposta vazia. Tente novamente.");
        }

        Object choices = resposta.get("choices");
        if (!(choices instanceof List<?> lista) || lista.isEmpty()) {
            throw new IaIndisponivelException("A IA devolveu uma resposta em formato inesperado.");
        }

        Object primeira = lista.get(0);
        if (!(primeira instanceof Map<?, ?> escolha)) {
            throw new IaIndisponivelException("A IA devolveu uma resposta em formato inesperado.");
        }

        Object mensagem = escolha.get("message");
        if (!(mensagem instanceof Map<?, ?> m)) {
            throw new IaIndisponivelException("A IA devolveu uma resposta em formato inesperado.");
        }

        Object conteudo = m.get("content");
        String texto = conteudo == null ? "" : String.valueOf(conteudo).trim();

        if (texto.isEmpty()) {
            // Resposta vazia e erro controlado, nunca sucesso silencioso: a tela
            // mostraria um bloco de sugestao em branco.
            throw new IaIndisponivelException("A IA não produziu texto para esta solicitação.");
        }
        if (texto.length() > MAX_CARACTERES_RESPOSTA) {
            log.warn("Resposta do Groq acima do teto ({} caracteres) — descartada.", texto.length());
            throw new IaIndisponivelException(
                    "A IA devolveu uma resposta longa demais. Tente novamente ou "
                    + "escreva o registro manualmente.");
        }
        return texto;
    }

    // ---------------------------------------------------------------- politica

    /** Mesma politica do provedor Anthropic — ver ClaudeClient.deveRepetir(). */
    private boolean deveRepetir(RestClientException e, long inicio) {
        if (e instanceof HttpClientErrorException) {
            return false;
        }
        long decorrido = System.currentTimeMillis() - inicio;
        if (decorrido >= orcamentoTotalMs) {
            log.warn("Sem orcamento para repetir a chamada do Groq ({}ms de {}ms).",
                    decorrido, orcamentoTotalMs);
            return false;
        }
        return true;
    }

    /**
     * Erro do Groq traduzido para o contrato interno. Mensagens pensadas para
     * o free tier: 429 aqui e cota diaria/minuto esgotada, nao pico passageiro.
     */
    private IaIndisponivelException traduzir(RestClientException e) {
        if (e instanceof HttpClientErrorException.TooManyRequests) {
            return new IaIndisponivelException(
                    "O limite de uso da IA foi atingido. Escreva o registro manualmente "
                    + "e tente a sugestão mais tarde.");
        }
        if (e instanceof HttpClientErrorException.Unauthorized
                || e instanceof HttpClientErrorException.Forbidden) {
            // Nao expoe a causa para a terapeuta: credencial e problema de
            // configuracao do ambiente, nao algo que ela possa resolver.
            log.error("Credencial do Groq recusada pelo provedor.");
            return new IaIndisponivelException(
                    "A assistência por IA não está disponível agora. Escreva o registro "
                    + "manualmente.");
        }
        return new IaIndisponivelException(
                "Não foi possível falar com a IA agora. Escreva o registro manualmente "
                + "e tente a sugestão mais tarde.");
    }

    private void registrarFalha() {
        ultimaFalhaMs = System.currentTimeMillis();
    }
}
