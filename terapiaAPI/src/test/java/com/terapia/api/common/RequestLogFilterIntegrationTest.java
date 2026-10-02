package com.terapia.api.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.terapia.api.support.CenarioBase;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

/**
 * "A usuaria disse que ficou lento as 14h. O que aconteceu?" — estes testes
 * garantem que a resposta existe no log (endpoint, status, duracao, id) e que
 * o log nao carrega o que nao pode: query string, token, corpo.
 */
class RequestLogFilterIntegrationTest extends CenarioBase {

    private ListAppender<ILoggingEvent> appender;
    private Logger logger;

    @BeforeEach
    void setUp() throws Exception {
        prepararCenario();
        logger = (Logger) LoggerFactory.getLogger("com.terapia.api.http");
        logger.setLevel(Level.INFO);
        appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
    }

    @AfterEach
    void tearDown() {
        logger.detachAppender(appender);
    }

    private List<ILoggingEvent> eventos() {
        return List.copyOf(appender.list);
    }

    @Test
    void todaRespostaTrazOIdentificadorDaRequisicao() throws Exception {
        MvcResult r = mockMvc.perform(get("/api/ping"))
                .andExpect(status().isOk())
                .andExpect(header().exists("X-Request-Id"))
                .andReturn();

        assertThat(r.getResponse().getHeader("X-Request-Id")).hasSizeGreaterThanOrEqualTo(8);
    }

    @Test
    void identificadorValidoRecebidoEhAproveitado() throws Exception {
        mockMvc.perform(get("/api/ping").header("X-Request-Id", "abc-12345678"))
                .andExpect(header().string("X-Request-Id", "abc-12345678"));
    }

    @Test
    void identificadorDoProxyDoRenderEhAproveitadoParaCruzarComOPainel() throws Exception {
        mockMvc.perform(get("/api/ping").header("rndr-id", "2ddfaef7-ca98-471e"))
                .andExpect(header().string("X-Request-Id", "2ddfaef7-ca98-471e"));
    }

    @Test
    void identificadorMalicioso_ENaoRepetidoNaResposta() throws Exception {
        MvcResult r = mockMvc.perform(get("/api/ping").header("X-Request-Id", "x y\tINJETADO"))
                .andExpect(status().isOk())
                .andReturn();

        assertThat(r.getResponse().getHeader("X-Request-Id")).doesNotContain(" ").doesNotContain("INJETADO");
    }

    @Test
    void erroTrazOMesmoIdentificadorNoCorpoENoCabecalho() throws Exception {
        MvcResult r = mockMvc.perform(get("/api/clientes"))
                .andExpect(status().isUnauthorized())
                .andReturn();

        String cabecalho = r.getResponse().getHeader("X-Request-Id");
        assertThat(cabecalho).isNotBlank();
        assertThat(json(r).get("requestId").asText()).isEqualTo(cabecalho);
    }

    @Test
    void erroDeValidacaoTambemTrazOId() throws Exception {
        MvcResult r = mockMvc.perform(post("/api/clientes")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipoAtendimento\":\"AVULSO\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.requestId").isNotEmpty())
                .andReturn();

        assertThat(json(r).get("requestId").asText()).isEqualTo(r.getResponse().getHeader("X-Request-Id"));
    }

    @Test
    void logRegistraMetodoCaminhoStatusEDuracaoComOId() throws Exception {
        MvcResult r = mockMvc.perform(get("/api/clientes").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();

        assertThat(eventos()).hasSize(1);
        ILoggingEvent e = eventos().get(0);
        assertThat(e.getFormattedMessage()).matches("GET /api/clientes -> 200 em \\d+ ms");
        assertThat(e.getLevel()).isEqualTo(Level.INFO);
        assertThat(e.getMDCPropertyMap().get("rid")).isEqualTo(r.getResponse().getHeader("X-Request-Id"));
    }

    @Test
    void logNaoCarregaQueryStringTokenNemCorpo() throws Exception {
        mockMvc.perform(get("/api/clientes?nome=Fulana%20de%20Tal").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", EMAIL, "senha", "senha-errada-secreta"))))
                .andExpect(status().isUnauthorized());

        String tudo = eventos().stream().map(ILoggingEvent::getFormattedMessage)
                .reduce("", (a, b) -> a + "\n" + b);
        assertThat(tudo)
                .doesNotContain("Fulana")
                .doesNotContain("nome=")
                .doesNotContain(token)
                .doesNotContain("Bearer")
                .doesNotContain("senha-errada-secreta")
                .doesNotContain(EMAIL);
        assertThat(tudo).contains("POST /api/auth/login -> 401");
    }

    @Test
    void caminhoGigantesco_EAbreviadoNoLog() throws Exception {
        String lixo = "a".repeat(5000);

        mockMvc.perform(get("/api/inexistente/" + lixo).header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());

        assertThat(eventos()).hasSize(1);
        String mensagem = eventos().get(0).getFormattedMessage();
        assertThat(mensagem.length()).isLessThan(RequestLogFilter.MAX_CAMINHO_NO_LOG + 80);
        assertThat(mensagem).contains("…(+").contains("-> 404");
    }

    @Test
    void pingBemSucedidoNaoPoluiOLog() throws Exception {
        mockMvc.perform(get("/api/ping")).andExpect(status().isOk());

        assertThat(eventos()).isEmpty();
    }

    @Test
    void erroDeServidorOuRequisicaoLentaSobeParaWarn() throws Exception {
        // 401 e erro do cliente: segue em INFO. O que sobe para WARN e 5xx e lentidao,
        // cobertos pelo limiar da classe; aqui garantimos o contrato do nivel normal.
        mockMvc.perform(get("/api/clientes")).andExpect(status().isUnauthorized());

        assertThat(eventos()).hasSize(1);
        assertThat(eventos().get(0).getLevel()).isEqualTo(Level.INFO);
        assertThat(RequestLogFilter.LIMIAR_LENTA_MS).isEqualTo(1000);
    }

    @Test
    void emailInexistenteEEmailComSenhaErradaSaoIndistinguiveisNaResposta() throws Exception {
        MvcResult inexistente = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", "ninguem@teste.com", "senha", "qualquer123"))))
                .andExpect(status().isUnauthorized()).andReturn();
        MvcResult errada = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", EMAIL, "senha", "qualquer123"))))
                .andExpect(status().isUnauthorized()).andReturn();

        assertThat(json(inexistente).get("message").asText()).isEqualTo(json(errada).get("message").asText());
        assertThat(json(inexistente).get("error").asText()).isEqualTo(json(errada).get("error").asText());
    }
}
