package com.terapia.api.prontuarios;

import com.terapia.api.support.CenarioBase;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Testes de integracao do Prontuario.
 *
 * Pre-requisito: docker compose up (banco terapia_test na 5433).
 */
class ProntuarioIntegrationTest extends CenarioBase {

    @Autowired ProntuarioRepository prontuarioRepository;

    private static final LocalDate DIA_DA_SESSAO = LocalDate.now().minusDays(10); // concluir exige que a sessao ja tenha comecado
    private static final LocalTime HORA_09 = LocalTime.of(9, 0);
    private static final LocalTime HORA_11 = LocalTime.of(11, 0);

    @BeforeEach
    void setUp() throws Exception {
        prepararCenario();
    }

    // -- criacao --------------------------------------------------------------

    @Test
    void registrarProntuarioDeSessaoConcluidaRetorna201() throws Exception {
        String agendamentoId = criarAgendamentoConcluido(DIA_DA_SESSAO, HORA_09);

        mockMvc.perform(post("/api/prontuarios")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpo(agendamentoId, "Dores no trapezio")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.agendamentoId").value(agendamentoId))
                .andExpect(jsonPath("$.nomeCliente").value("Cliente Teste"))
                .andExpect(jsonPath("$.queixaPaciente").value("Dores no trapezio"))
                // Sem duracao informada, herda a do agendamento.
                .andExpect(jsonPath("$.duracao").value(60));
    }

    @Test
    void registrarProntuarioDeSessaoAindaAgendadaRetorna422() throws Exception {
        String agendamentoId = criarAgendamento(DIA_DA_SESSAO, HORA_09, 60);

        mockMvc.perform(post("/api/prontuarios")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpo(agendamentoId, "Queixa qualquer")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error").value("OPERACAO_INVALIDA"));
    }

    @Test
    void segundoProntuarioParaMesmaSessaoRetorna409() throws Exception {
        String agendamentoId = criarAgendamentoConcluido(DIA_DA_SESSAO, HORA_09);
        criarProntuario(agendamentoId, "Primeira anotacao");

        mockMvc.perform(post("/api/prontuarios")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpo(agendamentoId, "Tentativa duplicada")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("REGRA_DE_NEGOCIO_VIOLADA"));
    }

    @Test
    void registrarProntuarioDeSessaoInexistenteRetorna404() throws Exception {
        mockMvc.perform(post("/api/prontuarios")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpo(UUID.randomUUID().toString(), "Queixa")))
                .andExpect(status().isNotFound());
    }

    @Test
    void textoClinicoAcimaDoLimiteRetorna400() throws Exception {
        String agendamentoId = criarAgendamentoConcluido(DIA_DA_SESSAO, HORA_09);

        mockMvc.perform(post("/api/prontuarios")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpo(agendamentoId, "x".repeat(5001))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("DADOS_INVALIDOS"));
    }

    // -- leitura, edicao e historico ------------------------------------------

    @Test
    void buscarProntuarioPelaSessaoRetornaRegistro() throws Exception {
        String agendamentoId = criarAgendamentoConcluido(DIA_DA_SESSAO, HORA_09);
        criarProntuario(agendamentoId, "Tensao cervical");

        mockMvc.perform(get("/api/agendamentos/" + agendamentoId + "/prontuario")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.queixaPaciente").value("Tensao cervical"));
    }

    @Test
    void sessaoSemProntuarioRetorna404() throws Exception {
        String agendamentoId = criarAgendamentoConcluido(DIA_DA_SESSAO, HORA_09);

        mockMvc.perform(get("/api/agendamentos/" + agendamentoId + "/prontuario")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    @Test
    void atualizarProntuarioAlteraRegistro() throws Exception {
        String agendamentoId = criarAgendamentoConcluido(DIA_DA_SESSAO, HORA_09);
        String prontuarioId = criarProntuario(agendamentoId, "Queixa inicial");

        Map<String, Object> dados = new LinkedHashMap<>();
        dados.put("queixaPaciente", "Queixa revisada");
        dados.put("feedbackPos", "Alivio imediato");

        mockMvc.perform(put("/api/prontuarios/" + prontuarioId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dados)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.queixaPaciente").value("Queixa revisada"))
                .andExpect(jsonPath("$.feedbackPos").value("Alivio imediato"));
    }

    @Test
    void historicoDoClienteVemDoMaisRecenteParaOMaisAntigo() throws Exception {
        String antiga = criarAgendamentoConcluido(DIA_DA_SESSAO, HORA_09);
        String recente = criarAgendamentoConcluido(DIA_DA_SESSAO.plusDays(3), HORA_11);
        criarProntuario(antiga, "Sessao antiga");
        criarProntuario(recente, "Sessao recente");

        mockMvc.perform(get("/api/clientes/" + clienteId + "/prontuarios")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].queixaPaciente").value("Sessao recente"))
                .andExpect(jsonPath("$[1].queixaPaciente").value("Sessao antiga"));
    }

    @Test
    void clienteSemProntuarioRetornaListaVazia() throws Exception {
        mockMvc.perform(get("/api/clientes/" + clienteId + "/prontuarios")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void excluirProntuarioRemoveRegistro() throws Exception {
        String agendamentoId = criarAgendamentoConcluido(DIA_DA_SESSAO, HORA_09);
        String prontuarioId = criarProntuario(agendamentoId, "Registro a remover");

        mockMvc.perform(delete("/api/prontuarios/" + prontuarioId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/prontuarios/" + prontuarioId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    // -- autorizacao ----------------------------------------------------------

    @Test
    void semTokenNenhumDadoClinicoEhExposto() throws Exception {
        String agendamentoId = criarAgendamentoConcluido(DIA_DA_SESSAO, HORA_09);
        String prontuarioId = criarProntuario(agendamentoId, "Conteudo sensivel");

        mockMvc.perform(get("/api/prontuarios/" + prontuarioId))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/clientes/" + clienteId + "/prontuarios"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/agendamentos/" + agendamentoId + "/prontuario"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/prontuarios")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpo(agendamentoId, "x")))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/prontuarios/" + prontuarioId))
                .andExpect(status().isUnauthorized());
    }

    // -- helpers --------------------------------------------------------------

    private String corpo(String agendamentoId, String queixa) throws Exception {
        return objectMapper.writeValueAsString(Map.of(
                "agendamentoId", agendamentoId,
                "dados", Map.of("queixaPaciente", queixa)));
    }

    private String criarProntuario(String agendamentoId, String queixa) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/prontuarios")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpo(agendamentoId, queixa)))
                .andExpect(status().isCreated()).andReturn();
        return json(result).get("id").asText();
    }
}
