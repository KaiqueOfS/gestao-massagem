package com.terapia.api.agendamentos;

import com.terapia.api.auth.entity.RefreshTokenRepository;
import com.terapia.api.clientes.Cliente;
import com.terapia.api.clientes.ClienteRepository;
import com.terapia.api.clientes.TipoAtendimento;
import com.terapia.api.usuario.Usuario;
import com.terapia.api.usuario.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Testes de integracao do modulo Agendamentos.
 *
 * Pre-requisito: docker compose up em /c/ProjetoCliente/terapiaAPI.
 */
class AgendamentoIntegrationTest extends com.terapia.api.support.IntegrationTestBase {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired AgendamentoRepository agendamentoRepository;
    @Autowired ClienteRepository clienteRepository;
    @Autowired UsuarioRepository usuarioRepository;
    @Autowired RefreshTokenRepository refreshTokenRepository;
    @Autowired PasswordEncoder passwordEncoder;

    private static final String EMAIL = "terapeuta@teste.com";
    private static final String SENHA = "senhaSegura123";

    // Datas estáveis relativas ao dia de execução
    private static final LocalDate AMANHA = LocalDate.now().plusDays(1);
    private static final LocalDate DEPOIS_DE_AMANHA = LocalDate.now().plusDays(2);
    private static final LocalDate ONTEM = LocalDate.now().minusDays(1);
    private static final LocalTime HORA_10 = LocalTime.of(10, 0);
    private static final LocalTime HORA_14 = LocalTime.of(14, 0);

    private String token;
    private UUID clienteId;

    @BeforeEach
    void setUp() throws Exception {
        usuarioRepository.save(new Usuario("Terapeuta Teste", EMAIL, passwordEncoder.encode(SENHA)));
        token = login();

        Cliente cliente = clienteRepository.save(
                new Cliente("Cliente Teste", null, null, null, null, null, null, null, null, null, TipoAtendimento.AVULSO));
        clienteId = cliente.getId();
    }

    // ── helpers ───────────────────────────────────────────────────────────────

    private String login() throws Exception {
        String body = objectMapper.writeValueAsString(Map.of("email", EMAIL, "senha", SENHA));
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .get("accessToken").asText();
    }

    private String criarAgendamento(LocalDate data, LocalTime hora) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("clienteId", clienteId.toString());
        body.put("data", data.toString());
        body.put("hora", hora.toString());
        body.put("duracao", 50);
        body.put("tipoTerapia", "Terapia Cognitivo-Comportamental");

        MvcResult result = mockMvc.perform(post("/api/agendamentos")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andReturn();

        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText();
    }

    private String buildBody(Object... keysAndValues) throws Exception {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < keysAndValues.length; i += 2) {
            map.put((String) keysAndValues[i], keysAndValues[i + 1]);
        }
        return objectMapper.writeValueAsString(map);
    }

    // ── autenticação ──────────────────────────────────────────────────────────

    @Test
    void semTokenRetorna401EmTodosOsEndpoints() throws Exception {
        mockMvc.perform(get("/api/agendamentos")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/agendamentos/" + UUID.randomUUID())).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/agendamentos").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/agendamentos/" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(patch("/api/agendamentos/" + UUID.randomUUID() + "/status")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/agendamentos/" + UUID.randomUUID())).andExpect(status().isUnauthorized());
    }

    // ── criação ───────────────────────────────────────────────────────────────

    @Test
    void criarAgendamentoValidoRetorna201() throws Exception {
        String body = buildBody(
                "clienteId", clienteId.toString(),
                "data", AMANHA.toString(),
                "hora", HORA_10.toString(),
                "duracao", 50,
                "tipoTerapia", "TCC"
        );

        mockMvc.perform(post("/api/agendamentos")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.nomeCliente").value("Cliente Teste"))
                .andExpect(jsonPath("$.status").value("AGENDADO"))
                .andExpect(jsonPath("$.tipoTerapia").value("TCC"));
    }

    /**
     * Regra de produto (README, "Sessao retroativa"): uma sessao que ja
     * aconteceu pode ser registrada, porque o prontuario precisa da data real.
     * Recusar o passado empurrava a terapeuta a agendar no futuro so para
     * poder concluir.
     */
    @Test
    void criarComDataNoPassadoRetorna201() throws Exception {
        mockMvc.perform(post("/api/agendamentos")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(buildBody(
                                "clienteId", clienteId.toString(),
                                "data", ONTEM.toString(),
                                "hora", HORA_10.toString(),
                                "duracao", 50,
                                "tipoTerapia", "TCC")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("AGENDADO"))
                .andExpect(jsonPath("$.data").value(ONTEM.toString()));
    }

    @Test
    void anoDigitadoErradoRetorna422() throws Exception {
        for (String data : new String[] {"1999-12-31", LocalDate.now().plusYears(6).toString()}) {
            mockMvc.perform(post("/api/agendamentos")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(buildBody(
                                    "clienteId", clienteId.toString(),
                                    "data", data,
                                    "hora", HORA_10.toString(),
                                    "duracao", 50,
                                    "tipoTerapia", "TCC")))
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.error").value("OPERACAO_INVALIDA"));
        }
    }

    @Test
    void naoConcluiSessaoQueAindaNaoComecou() throws Exception {
        String id = criarAgendamento(AMANHA, HORA_10);

        mockMvc.perform(patch("/api/agendamentos/" + id + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(buildBody("status", "CONCLUIDO")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("ainda não começou")));

        // E a sessao continua AGENDADA: a recusa nao muda nada.
        mockMvc.perform(get("/api/agendamentos/" + id).header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.status").value("AGENDADO"));
    }

    @Test
    void sessaoDeHojeSoConcluiDepoisDoHorarioDeInicio() throws Exception {
        LocalDate hoje = LocalDate.now();
        // 00:00 de hoje ja comecou em qualquer hora do dia; 22:00 so "ainda nao
        // comecou" ate 22:00 — por isso o segundo caso se aplica antes desse horario.
        String jaComecou = criarAgendamento(hoje, LocalTime.of(0, 0));
        mockMvc.perform(patch("/api/agendamentos/" + jaComecou + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(buildBody("status", "CONCLUIDO")))
                .andExpect(status().isOk());

        org.junit.jupiter.api.Assumptions.assumeTrue(LocalTime.now().isBefore(LocalTime.of(21, 59)));
        String aindaNao = criarAgendamento(hoje, LocalTime.of(22, 0));
        mockMvc.perform(patch("/api/agendamentos/" + aindaNao + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(buildBody("status", "CONCLUIDO")))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void cancelarSessaoFuturaContinuaPermitido() throws Exception {
        String id = criarAgendamento(AMANHA, HORA_10);

        mockMvc.perform(patch("/api/agendamentos/" + id + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(buildBody("status", "CANCELADO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELADO"));
    }

    @Test
    void sessaoNoPassadoTambemNaoPodeSobreporOutra() throws Exception {
        criarAgendamento(ONTEM, HORA_10);

        mockMvc.perform(post("/api/agendamentos")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(buildBody(
                                "clienteId", clienteId.toString(),
                                "data", ONTEM.toString(),
                                "hora", "10:30:00",
                                "duracao", 30,
                                "tipoTerapia", "TCC")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("das 10:00 às 10:50")));
    }

    @Test
    void criarComHorarioDuplicadoRetorna409() throws Exception {
        criarAgendamento(AMANHA, HORA_10);

        String body = buildBody(
                "clienteId", clienteId.toString(),
                "data", AMANHA.toString(),
                "hora", HORA_10.toString(),
                "duracao", 60,
                "tipoTerapia", "Psicanálise"
        );

        mockMvc.perform(post("/api/agendamentos")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("REGRA_DE_NEGOCIO_VIOLADA"));
    }

    @Test
    void criarComClienteInexistenteRetorna404() throws Exception {
        String body = buildBody(
                "clienteId", UUID.randomUUID().toString(),
                "data", AMANHA.toString(),
                "hora", HORA_10.toString(),
                "duracao", 50,
                "tipoTerapia", "TCC"
        );

        mockMvc.perform(post("/api/agendamentos")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("RECURSO_NAO_ENCONTRADO"));
    }

    @Test
    void criarSemCamposObrigatoriosRetorna400() throws Exception {
        mockMvc.perform(post("/api/agendamentos")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("DADOS_INVALIDOS"));
    }

    // ── listagem e filtros ────────────────────────────────────────────────────

    @Test
    /** A agenda e lida em ordem cronologica crescente: o proximo horario primeiro. */
    void listarTodosRetornaOrdenadoCronologicamente() throws Exception {
        criarAgendamento(DEPOIS_DE_AMANHA, HORA_10);
        criarAgendamento(AMANHA, HORA_14);

        mockMvc.perform(get("/api/agendamentos")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].data").value(AMANHA.toString()))
                .andExpect(jsonPath("$[1].data").value(DEPOIS_DE_AMANHA.toString()));
    }

    @Test
    void filtrarPorDataRetornaSomenteAquelesDia() throws Exception {
        criarAgendamento(AMANHA, HORA_10);
        criarAgendamento(DEPOIS_DE_AMANHA, HORA_14);

        mockMvc.perform(get("/api/agendamentos?data=" + AMANHA)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].data").value(AMANHA.toString()));
    }

    @Test
    void filtrarPorStatusRetornaSomenteAqueleStatus() throws Exception {
        String id = criarAgendamento(AMANHA, HORA_10);
        criarAgendamento(DEPOIS_DE_AMANHA, HORA_14);

        // cancela o primeiro
        mockMvc.perform(patch("/api/agendamentos/" + id + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(buildBody("status", "CANCELADO")))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/agendamentos?status=AGENDADO")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].status").value("AGENDADO"));

        mockMvc.perform(get("/api/agendamentos?status=CANCELADO")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].status").value("CANCELADO"));
    }

    @Test
    void filtrarPorDataEStatusCombinados() throws Exception {
        String id = criarAgendamento(ONTEM, HORA_10);
        criarAgendamento(ONTEM, HORA_14);

        // conclui o primeiro
        mockMvc.perform(patch("/api/agendamentos/" + id + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(buildBody("status", "CONCLUIDO")))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/agendamentos?data=" + ONTEM + "&status=AGENDADO")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].status").value("AGENDADO"));
    }

    // ── busca por ID ──────────────────────────────────────────────────────────

    @Test
    void buscarPorIdValidoRetorna200() throws Exception {
        String id = criarAgendamento(AMANHA, HORA_10);

        mockMvc.perform(get("/api/agendamentos/" + id)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.nomeCliente").value("Cliente Teste"));
    }

    @Test
    void buscarPorIdInexistenteRetorna404() throws Exception {
        mockMvc.perform(get("/api/agendamentos/" + UUID.randomUUID())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("RECURSO_NAO_ENCONTRADO"));
    }

    // ── atualização ───────────────────────────────────────────────────────────

    @Test
    void atualizarAgendamentoRetorna200() throws Exception {
        String id = criarAgendamento(AMANHA, HORA_10);

        String updateBody = buildBody(
                "clienteId", clienteId.toString(),
                "data", DEPOIS_DE_AMANHA.toString(),
                "hora", HORA_14.toString(),
                "duracao", 90,
                "tipoTerapia", "Psicanálise"
        );

        mockMvc.perform(put("/api/agendamentos/" + id)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value(DEPOIS_DE_AMANHA.toString()))
                .andExpect(jsonPath("$.hora").value("14:00:00"))
                .andExpect(jsonPath("$.duracao").value(90))
                .andExpect(jsonPath("$.tipoTerapia").value("Psicanálise"));
    }

    @Test
    void atualizarAgendamentoInexistenteRetorna404() throws Exception {
        String body = buildBody(
                "clienteId", clienteId.toString(),
                "data", AMANHA.toString(),
                "hora", HORA_10.toString(),
                "duracao", 50,
                "tipoTerapia", "TCC"
        );

        mockMvc.perform(put("/api/agendamentos/" + UUID.randomUUID())
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isNotFound());
    }

    // ── alteração de status ───────────────────────────────────────────────────

    @Test
    void alterarStatusAgendadoParaConcluidoRetorna200ComTimestamp() throws Exception {
        String id = criarAgendamento(ONTEM, HORA_10);

        mockMvc.perform(patch("/api/agendamentos/" + id + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(buildBody("status", "CONCLUIDO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONCLUIDO"))
                .andExpect(jsonPath("$.concluidoEm").isNotEmpty())
                .andExpect(jsonPath("$.canceladoEm").isEmpty());
    }

    @Test
    void alterarStatusAgendadoParaCanceladoRetorna200ComTimestamp() throws Exception {
        String id = criarAgendamento(AMANHA, HORA_10);

        mockMvc.perform(patch("/api/agendamentos/" + id + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(buildBody("status", "CANCELADO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELADO"))
                .andExpect(jsonPath("$.canceladoEm").isNotEmpty())
                .andExpect(jsonPath("$.concluidoEm").isEmpty());
    }

    @Test
    void alterarStatusConcluidoParaAgendadoRetorna422() throws Exception {
        String id = criarAgendamento(ONTEM, HORA_10);

        mockMvc.perform(patch("/api/agendamentos/" + id + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(buildBody("status", "CONCLUIDO")))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/agendamentos/" + id + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(buildBody("status", "AGENDADO")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error").value("OPERACAO_INVALIDA"));
    }

    @Test
    void alterarStatusCanceladoParaConcluidoRetorna422() throws Exception {
        String id = criarAgendamento(AMANHA, HORA_10);

        mockMvc.perform(patch("/api/agendamentos/" + id + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(buildBody("status", "CANCELADO")))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/agendamentos/" + id + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(buildBody("status", "CONCLUIDO")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error").value("OPERACAO_INVALIDA"));
    }

    // ── exclusão ──────────────────────────────────────────────────────────────

    @Test
    void deletarAgendamentoAgendadoRetorna204() throws Exception {
        String id = criarAgendamento(AMANHA, HORA_10);

        mockMvc.perform(delete("/api/agendamentos/" + id)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/agendamentos/" + id)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    @Test
    void deletarAgendamentoConcluidoRetorna422() throws Exception {
        String id = criarAgendamento(ONTEM, HORA_10);

        mockMvc.perform(patch("/api/agendamentos/" + id + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(buildBody("status", "CONCLUIDO")))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/agendamentos/" + id)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error").value("OPERACAO_INVALIDA"));
    }

    @Test
    void deletarAgendamentoInexistenteRetorna404() throws Exception {
        mockMvc.perform(delete("/api/agendamentos/" + UUID.randomUUID())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }
}
