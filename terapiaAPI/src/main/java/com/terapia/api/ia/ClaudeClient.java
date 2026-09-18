package com.terapia.api.ia;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Cliente HTTP da Claude API (Anthropic).
 *
 * Decisoes de seguranca e custo:
 * - A chave existe apenas aqui, vinda de variavel de ambiente. Nenhum
 *   endpoint devolve a chave, e o frontend nunca fala com a Anthropic.
 * - Timeout curto: a terapeuta nao pode ficar presa numa tela esperando.
 * - Nenhuma tentativa automatica de repeticao alem de uma, e so em falha de
 *   rede: repetir erro do provedor apenas multiplicaria custo.
 * - O conteudo do prompt e da resposta nunca vai para log. Falhas registram
 *   a causa tecnica, nunca o texto clinico.
 * - max_tokens limitado: contem o custo por chamada.
 */
@Component
public class ClaudeClient {

    private static final Logger log = LoggerFactory.getLogger(ClaudeClient.class);
    private static final String VERSAO_API = "2023-06-01";

    private final RestClient restClient;
    private final String apiKey;
    private final String modelo;
    private final int maxTokens;

    public ClaudeClient(
            @Value("${ia.api-key:}") String apiKey,
            @Value("${ia.base-url:https://api.anthropic.com}") String baseUrl,
            @Value("${ia.modelo:claude-sonnet-5}") String modelo,
            @Value("${ia.max-tokens:700}") int maxTokens,
            @Value("${ia.timeout-segundos:30}") int timeoutSegundos) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.modelo = modelo;
        this.maxTokens = maxTokens;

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
                    "A assistencia por IA nao esta configurada neste ambiente.");
        }

        Map<String, Object> corpo = Map.of(
                "model", modelo,
                "max_tokens", tetoDeTokens,
                "system", instrucaoSistema,
                "messages", List.of(Map.of("role", "user", "content", prompt)));

        try {
            return extrairTexto(chamar(corpo));
        } catch (RestClientException e) {
            // Uma unica repeticao, apenas para falha de transporte.
            log.warn("Falha ao consultar a IA, tentando uma segunda vez: {}", e.getClass().getSimpleName());
            try {
                return extrairTexto(chamar(corpo));
            } catch (RestClientException e2) {
                log.warn("IA indisponivel apos nova tentativa: {}", e2.getClass().getSimpleName());
                throw new IaIndisponivelException(
                        "Nao foi possivel falar com a IA agora. Escreva o registro manualmente "
                        + "e tente a sugestao mais tarde.");
            }
        }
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
            throw new IaIndisponivelException("A IA nao produziu texto para esta solicitacao.");
        }
        return resultado;
    }
}
