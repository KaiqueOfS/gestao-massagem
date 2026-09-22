package com.terapia.api.ia;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * O provedor Groq contra um servidor HTTP local.
 *
 * Servidor de verdade, e nao mock de cliente, de proposito: o que precisa ser
 * verificado e o que sai na rede — o header Authorization, o reasoning_effort
 * explicito, a forma OpenAI das mensagens e o json_schema strict. Um mock do
 * RestClient provaria apenas que o codigo chama a si mesmo.
 *
 * Roda em localhost. Nao depende da internet nem da API real do Groq.
 */
class GroqProviderTest {

    private static final String CHAVE_FICTICIA = "gsk_chave_de_teste_nao_e_real_000000";
    private static final String SISTEMA = "Voce apoia uma terapeuta corporal.";
    private static final String PROMPT = "Queixa: tensao na regiao cervical.";

    private final ObjectMapper objectMapper = new ObjectMapper();

    private HttpServer servidor;
    private String baseUrl;

    /** Ultimo corpo recebido pelo servidor, para inspecionar o que foi enviado. */
    private final AtomicReference<String> corpoRecebido = new AtomicReference<>();
    private final AtomicReference<String> authRecebido = new AtomicReference<>();
    private final AtomicReference<String> caminhoRecebido = new AtomicReference<>();
    private final AtomicInteger chamadas = new AtomicInteger();

    @BeforeEach
    void subirServidor() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        baseUrl = "http://127.0.0.1:" + servidor.getAddress().getPort();
    }

    @AfterEach
    void pararServidor() {
        if (servidor != null) {
            servidor.stop(0);
        }
    }

    // ------------------------------------------------------------ configuracao

    @Test
    void semApiKeyNaoChamaOProvedorEAvisaQueNaoEstaConfigurado() {
        responder(200, respostaOk("qualquer coisa"));
        GroqProvider provedor = criar("");

        assertFalse(provedor.configurado());

        IaIndisponivelException e = assertThrows(IaIndisponivelException.class,
                () -> provedor.completar(SISTEMA, PROMPT, 700));

        assertTrue(e.getMessage().contains("não está configurada"));
        assertEquals(0, chamadas.get(), "Sem chave, nao pode haver chamada de rede.");
    }

    @Test
    void comConfiguracaoValidaFicaDisponivel() {
        responder(200, respostaOk("texto"));
        GroqProvider provedor = criar(CHAVE_FICTICIA);

        assertTrue(provedor.configurado());
        assertEquals("openai/gpt-oss-120b", provedor.getModelo());
    }

    // ------------------------------------------------------------- o que sai

    @Test
    void enviaParaOEndpointDeChatCompletionsComBearerEModeloConfigurado() {
        responder(200, respostaOk("sugestao"));
        criar(CHAVE_FICTICIA).completar(SISTEMA, PROMPT, 700);

        assertEquals("/chat/completions", caminhoRecebido.get());
        assertEquals("Bearer " + CHAVE_FICTICIA, authRecebido.get());

        JsonNode corpo = corpo();
        assertEquals("openai/gpt-oss-120b", corpo.path("model").asString());
        assertEquals(700, corpo.path("max_completion_tokens").asInt());
    }

    @Test
    void modeloPodeSerSobrescritoPorConfiguracao() {
        responder(200, respostaOk("sugestao"));
        GroqProvider provedor = new GroqProvider(
                CHAVE_FICTICIA, baseUrl, "openai/gpt-oss-20b", 700, 5);

        provedor.completar(SISTEMA, PROMPT, 700);

        assertEquals("openai/gpt-oss-20b", provedor.getModelo());
        assertEquals("openai/gpt-oss-20b", corpo().path("model").asString());
    }

    /**
     * Sao modelos de raciocinio: sem este parametro explicito o esforco padrao
     * varia, consome o orcamento de tokens e pode truncar a resposta util.
     */
    @Test
    void enviaReasoningEffortLowExplicitamente() {
        responder(200, respostaOk("sugestao"));
        criar(CHAVE_FICTICIA).completar(SISTEMA, PROMPT, 700);

        assertEquals("low", corpo().path("reasoning_effort").asString(),
                "reasoning_effort precisa ser explicito em toda chamada.");
    }

    @Test
    void enviaInstrucaoDeSistemaEPromptNaFormaOpenAI() {
        responder(200, respostaOk("sugestao"));
        criar(CHAVE_FICTICIA).completar(SISTEMA, PROMPT, 700);

        JsonNode mensagens = corpo().path("messages");
        assertEquals(2, mensagens.size());
        assertEquals("system", mensagens.get(0).path("role").asString());
        assertEquals(SISTEMA, mensagens.get(0).path("content").asString());
        assertEquals("user", mensagens.get(1).path("role").asString());
        assertEquals(PROMPT, mensagens.get(1).path("content").asString());
    }

    @Test
    void geracaoLivreNaoEnviaResponseFormat() {
        responder(200, respostaOk("sugestao"));
        criar(CHAVE_FICTICIA).completar(SISTEMA, PROMPT, 700);

        assertTrue(corpo().path("response_format").isMissingNode(),
                "Sugestao de tecnicas e texto livre: nao deve impor schema.");
    }

    @Test
    void planoEnviaJsonSchemaStrictComOsCamposDoParser() {
        responder(200, respostaOk("{\"frequencia\":\"1x por semana\"}"));
        criar(CHAVE_FICTICIA).completarEstruturado(
                SISTEMA, PROMPT, 1600, EsquemaDoPlano.json());

        JsonNode formato = corpo().path("response_format");
        assertEquals("json_schema", formato.path("type").asString());
        assertTrue(formato.path("json_schema").path("strict").asBoolean(),
                "O plano precisa de strict=true para o formato ser garantido.");

        JsonNode esquema = formato.path("json_schema").path("schema");
        JsonNode propriedades = esquema.path("properties");
        assertTrue(propriedades.has("frequencia"));
        assertTrue(propriedades.has("terapia"));
        assertTrue(propriedades.has("metas"));

        // Os nomes vêm do LeitorDeSugestaoDePlano, que continua sendo a autoridade.
        JsonNode terapia = propriedades.path("terapia").path("properties");
        for (String campo : List.of("modalidade", "objetivo", "tecnicas", "regioes",
                "duracaoSugerida", "justificativa", "pontosDeAtencao", "alternativas")) {
            assertTrue(terapia.has(campo), "Campo do parser ausente no schema: " + campo);
        }
    }

    // ------------------------------------------------------------- o que volta

    @Test
    void respostaNormalDevolveOTextoDaPrimeiraEscolha() {
        responder(200, respostaOk("Liberacao miofascial na regiao indicada."));

        String texto = criar(CHAVE_FICTICIA).completar(SISTEMA, PROMPT, 700);

        assertEquals("Liberacao miofascial na regiao indicada.", texto);
        assertEquals(1, chamadas.get());
    }

    @Test
    void respostaVaziaViraErroControladoENaoSucesso() {
        responder(200, respostaOk(""));

        IaIndisponivelException e = assertThrows(IaIndisponivelException.class,
                () -> criar(CHAVE_FICTICIA).completar(SISTEMA, PROMPT, 700));

        assertTrue(e.getMessage().contains("não produziu texto"));
    }

    @Test
    void respostaSemChoicesViraErroControlado() {
        responder(200, "{\"id\":\"x\"}");

        assertThrows(IaIndisponivelException.class,
                () -> criar(CHAVE_FICTICIA).completar(SISTEMA, PROMPT, 700));
    }

    // ------------------------------------------------------------------ erros

    @Test
    void erro401NaoRepeteENaoVazaACausa() {
        responder(401, "{\"error\":{\"message\":\"Invalid API Key\"}}");

        IaIndisponivelException e = assertThrows(IaIndisponivelException.class,
                () -> criar(CHAVE_FICTICIA).completar(SISTEMA, PROMPT, 700));

        assertEquals(1, chamadas.get(), "Credencial recusada nao melhora repetindo.");
        assertFalse(e.getMessage().contains("API Key"),
                "A mensagem da terapeuta nao pode expor detalhe de credencial.");
    }

    @Test
    void erro429NaoRepeteEAvisaSobreLimiteDeUso() {
        responder(429, "{\"error\":{\"message\":\"Rate limit reached\"}}");

        IaIndisponivelException e = assertThrows(IaIndisponivelException.class,
                () -> criar(CHAVE_FICTICIA).completar(SISTEMA, PROMPT, 700));

        assertEquals(1, chamadas.get(),
                "Repetir um 429 imediatamente piora o proprio limite do free tier.");
        assertTrue(e.getMessage().contains("limite de uso"));
    }

    @Test
    void erro5xxRepeteUmaUnicaVez() {
        responder(500, "{\"error\":{\"message\":\"internal\"}}");

        assertThrows(IaIndisponivelException.class,
                () -> criar(CHAVE_FICTICIA).completar(SISTEMA, PROMPT, 700));

        assertEquals(2, chamadas.get(), "5xx e transitorio: uma repeticao, nunca mais que isso.");
    }

    @Test
    void timeoutNaoDobraAEspera() {
        // Servidor que nunca responde dentro do prazo.
        servidor.createContext("/chat/completions", troca -> {
            chamadas.incrementAndGet();
            try {
                Thread.sleep(3_000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            responderTroca(troca, 200, respostaOk("tarde demais"));
        });
        servidor.start();

        // Orcamento total de 1s: a primeira tentativa consome tudo.
        GroqProvider provedor = new GroqProvider(
                CHAVE_FICTICIA, baseUrl, "openai/gpt-oss-120b", 700, 1);

        long inicio = System.currentTimeMillis();
        assertThrows(IaIndisponivelException.class,
                () -> provedor.completar(SISTEMA, PROMPT, 700));
        long decorrido = System.currentTimeMillis() - inicio;

        assertEquals(1, chamadas.get(), "Sem orcamento, nao pode haver segunda tentativa.");
        assertTrue(decorrido < 2_500,
                "A espera nao pode dobrar o timeout; levou " + decorrido + "ms.");
    }

    // ---------------------------------------------------------------- segredo

    @Test
    void aChaveNuncaAparecaNaMensagemDeErro() {
        responder(500, "{\"error\":{\"message\":\"internal\"}}");

        IaIndisponivelException e = assertThrows(IaIndisponivelException.class,
                () -> criar(CHAVE_FICTICIA).completar(SISTEMA, PROMPT, 700));

        assertFalse(e.getMessage().contains(CHAVE_FICTICIA));
        assertFalse(e.getMessage().contains("gsk_"));
        assertFalse(e.getMessage().toLowerCase().contains("authorization"));
    }

    @Test
    void degradadoSoValeQuandoHaChaveEFalhaRecente() {
        responder(500, "{\"error\":{}}");
        GroqProvider semChave = criar("");
        assertFalse(semChave.degradado(), "Sem chave a IA esta desligada, nao degradada.");

        GroqProvider comChave = criar(CHAVE_FICTICIA);
        assertFalse(comChave.degradado(), "Sem falha ainda, nao ha degradacao.");

        assertThrows(IaIndisponivelException.class,
                () -> comChave.completar(SISTEMA, PROMPT, 700));
        assertTrue(comChave.degradado(), "Depois de falhar, o healthcheck precisa saber.");
    }

    // ------------------------------------------------------------------ apoio

    private GroqProvider criar(String chave) {
        return new GroqProvider(chave, baseUrl, "openai/gpt-oss-120b", 700, 5);
    }

    private JsonNode corpo() {
        return objectMapper.readTree(corpoRecebido.get());
    }

    private static String respostaOk(String conteudo) {
        String escapado = conteudo.replace("\\", "\\\\").replace("\"", "\\\"");
        return "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":\"" + escapado + "\"}}]}";
    }

    /** Servidor que responde sempre o mesmo, registrando o que recebeu. */
    private void responder(int status, String corpo) {
        servidor.createContext("/chat/completions", troca -> {
            chamadas.incrementAndGet();
            caminhoRecebido.set(troca.getRequestURI().getPath());
            authRecebido.set(troca.getRequestHeaders().getFirst("Authorization"));
            try (InputStream in = troca.getRequestBody()) {
                corpoRecebido.set(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            }
            responderTroca(troca, status, corpo);
        });
        servidor.start();
    }

    private static void responderTroca(com.sun.net.httpserver.HttpExchange troca,
            int status, String corpo) throws IOException {
        byte[] bytes = corpo.getBytes(StandardCharsets.UTF_8);
        troca.getResponseHeaders().add("Content-Type", "application/json");
        troca.sendResponseHeaders(status, bytes.length);
        troca.getResponseBody().write(bytes);
        troca.close();
    }
}
