package com.terapia.api.agendamentos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.terapia.api.support.CenarioBase;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Ponta a ponta da regra "sessao retroativa" (README, "Sessao retroativa e
 * permitida"): o que a terapeuta registra depois do fato precisa ficar com a
 * data REAL do atendimento em todos os lugares — agenda, prontuario, cobranca,
 * competencia do faturamento — e nunca com a data em que foi digitado.
 */
class SessaoRetroativaIntegrationTest extends CenarioBase {

    /** Bem no passado e num mes diferente do atual, para a data real nunca coincidir com "hoje". */
    private static final LocalDate DIA_REAL = LocalDate.now().minusMonths(2).withDayOfMonth(15);

    @BeforeEach
    void setUp() throws Exception {
        prepararCenario();
    }

    private MvcResult autenticado(org.springframework.test.web.servlet.RequestBuilder req) throws Exception {
        return mockMvc.perform(req).andReturn();
    }

    @Test
    void sessaoRetroativaCarregaADataRealPorTodoOHistorico() throws Exception {
        String id = criarAgendamento(DIA_REAL, LocalTime.of(9, 0), 60);

        // Edicao de sessao agendada no passado e permitida.
        Map<String, Object> corpo = new LinkedHashMap<>();
        corpo.put("clienteId", clienteId.toString());
        corpo.put("data", DIA_REAL.toString());
        corpo.put("hora", "10:00:00");
        corpo.put("duracao", 45);
        corpo.put("tipoTerapia", "Relaxante");
        mockMvc.perform(put("/api/agendamentos/" + id)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(corpo)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value(DIA_REAL.toString()));

        // Concluir: ja comecou (e do passado), entao pode.
        concluir(id);

        // Prontuario nasce com a data da SESSAO.
        mockMvc.perform(post("/api/prontuarios")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"agendamentoId\":\"" + id + "\",\"dados\":{\"queixaPaciente\":\"Cervical\"}}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.dataSessao").value(DIA_REAL.toString()))
                .andExpect(jsonPath("$.horaSessao").value("10:00:00"));

        // Cobranca: competencia = data da sessao, nao a de hoje.
        MvcResult lancamento = autenticado(post("/api/lancamentos")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"agendamentoId\":\"" + id + "\",\"valor\":200,\"formaPagamento\":\"PIX\","
                        + "\"status\":\"PENDENTE\",\"tipo\":\"AVULSO\"}"));
        assertThat(lancamento.getResponse().getStatus()).isEqualTo(201);
        assertThat(json(lancamento).get("data").asText()).isEqualTo(DIA_REAL.toString());

        // O faturamento do mes REAL da sessao a contabiliza; o do mes atual, nao.
        mockMvc.perform(get("/api/faturamento/resumo?mes=" + YearMonth.from(DIA_REAL))
                        .header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.aReceber").value(200.00))
                .andExpect(jsonPath("$.sessoesRealizadas").value(1));
        mockMvc.perform(get("/api/faturamento/resumo?mes=" + YearMonth.from(LocalDate.now()))
                        .header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.aReceber").value(0))
                .andExpect(jsonPath("$.sessoesRealizadas").value(0));

        // Agenda do dia real traz a sessao; a de hoje, nao.
        mockMvc.perform(get("/api/agendamentos?inicio=" + DIA_REAL + "&fim=" + DIA_REAL)
                        .header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].status").value("CONCLUIDO"));
        mockMvc.perform(get("/api/agendamentos?inicio=" + LocalDate.now() + "&fim=" + LocalDate.now())
                        .header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void sessaoRetroativaConcluidaSemProntuarioApareceComoPendenciaComASuaData() throws Exception {
        String id = criarAgendamento(DIA_REAL, LocalTime.of(14, 0), 60);
        concluir(id);

        mockMvc.perform(get("/api/dashboard").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.prontuariosPendentes").value(1))
                .andExpect(jsonPath("$.sessoesSemProntuario[0].data").value(DIA_REAL.toString()));
    }

    @Test
    void retroativaTambemRespeitaSobreposicao() throws Exception {
        criarAgendamento(DIA_REAL, LocalTime.of(9, 0), 60);

        Map<String, Object> corpo = new LinkedHashMap<>();
        corpo.put("clienteId", clienteId.toString());
        corpo.put("data", DIA_REAL.toString());
        corpo.put("hora", "09:30:00");
        corpo.put("duracao", 30);
        corpo.put("tipoTerapia", "Outra");
        mockMvc.perform(post("/api/agendamentos")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(corpo)))
                .andExpect(status().isConflict());
    }

    @Test
    void sessaoFuturaNaoPodeSerConcluidaMesmoDepoisDeEditada() throws Exception {
        LocalDate amanha = LocalDate.now().plusDays(1);
        String id = criarAgendamento(amanha, LocalTime.of(9, 0), 60);

        mockMvc.perform(patch("/api/agendamentos/" + id + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CONCLUIDO\"}"))
                .andExpect(status().isUnprocessableEntity());

        // E um prontuario/cobranca dessa sessao continua impossivel: ela nao esta concluida.
        mockMvc.perform(post("/api/prontuarios")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"agendamentoId\":\"" + id + "\",\"dados\":{\"queixaPaciente\":\"x\"}}"))
                .andExpect(status().isUnprocessableEntity());
    }
}
