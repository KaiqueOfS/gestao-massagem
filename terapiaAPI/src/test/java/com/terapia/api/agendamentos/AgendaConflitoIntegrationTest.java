package com.terapia.api.agendamentos;

import com.terapia.api.support.CenarioBase;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Conflito de agenda.
 *
 * Um agendamento ocupa um intervalo (hora + duracao), nao um instante. Estes
 * testes fixam esse comportamento: sessoes que se sobrepoem sao recusadas,
 * sessoes encostadas sao aceitas, e uma sessao cancelada libera o horario.
 */
class AgendaConflitoIntegrationTest extends CenarioBase {

    private static final LocalDate AMANHA = LocalDate.now().plusDays(1);

    @BeforeEach
    void setUp() throws Exception {
        prepararCenario();
    }

    @Test
    void sessaoQueComecaDentroDeOutraEmAndamentoRetorna409() throws Exception {
        // 09:00 + 90min ocupa ate 10:30.
        criarAgendamento(AMANHA, LocalTime.of(9, 0), 90);

        tentarCriar(AMANHA, LocalTime.of(10, 0), 60)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("REGRA_DE_NEGOCIO_VIOLADA"));
    }

    @Test
    void sessaoQueTerminaDentroDeOutraRetorna409() throws Exception {
        criarAgendamento(AMANHA, LocalTime.of(10, 0), 60);

        // 09:30 + 60min invade as 10:00.
        tentarCriar(AMANHA, LocalTime.of(9, 30), 60)
                .andExpect(status().isConflict());
    }

    @Test
    void sessaoQueEnglobaOutraRetorna409() throws Exception {
        criarAgendamento(AMANHA, LocalTime.of(10, 0), 30);

        tentarCriar(AMANHA, LocalTime.of(9, 0), 180)
                .andExpect(status().isConflict());
    }

    @Test
    void sessaoQueComecaExatamenteQuandoAOutraTerminaEhAceita() throws Exception {
        // 09:00 + 60min termina as 10:00; as 10:00 o horario esta livre.
        criarAgendamento(AMANHA, LocalTime.of(9, 0), 60);

        tentarCriar(AMANHA, LocalTime.of(10, 0), 60)
                .andExpect(status().isCreated());
    }

    @Test
    void sessaoCanceladaLiberaOHorario() throws Exception {
        String id = criarAgendamento(AMANHA, LocalTime.of(9, 0), 60);

        mockMvc.perform(patch("/api/agendamentos/" + id + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CANCELADO\"}"))
                .andExpect(status().isOk());

        tentarCriar(AMANHA, LocalTime.of(9, 0), 60)
                .andExpect(status().isCreated());
    }

    @Test
    void sessaoConcluidaContinuaOcupandoOHorario() throws Exception {
        String id = criarAgendamento(AMANHA.minusDays(4), LocalTime.of(9, 0), 60);
        concluir(id);

        tentarCriar(AMANHA.minusDays(4), LocalTime.of(9, 30), 60)
                .andExpect(status().isConflict());
    }

    @Test
    void sessaoQueUltrapassaAMeiaNoiteRetorna422() throws Exception {
        tentarCriar(AMANHA, LocalTime.of(23, 30), 120)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error").value("OPERACAO_INVALIDA"));
    }

    /**
     * Terminar exatamente a meia-noite nao e ultrapassar. A comparacao por
     * LocalTime rejeitava este caso porque 00:00 nao e "depois" de 23:00.
     */
    @Test
    void sessaoQueTerminaExatamenteAMeiaNoiteEhAceita() throws Exception {
        tentarCriar(AMANHA, LocalTime.of(23, 0), 60)
                .andExpect(status().isCreated());
    }

    @Test
    void sessaoQueTerminaUmMinutoDepoisDaMeiaNoiteRetorna422() throws Exception {
        tentarCriar(AMANHA, LocalTime.of(23, 0), 61)
                .andExpect(status().isUnprocessableEntity());
    }

    /**
     * Duplo envio do mesmo formulario. A checagem de sobreposicao roda em
     * memoria e nao serializa requisicoes simultaneas; o indice unico parcial
     * no banco e o que garante uma unica sessao por horario.
     */
    @Test
    void duploEnvioNoMesmoHorarioGravaUmaSessaoSo() throws Exception {
        tentarCriar(AMANHA, LocalTime.of(16, 0), 60).andExpect(status().isCreated());
        tentarCriar(AMANHA, LocalTime.of(16, 0), 60).andExpect(status().isConflict());

        mockMvc.perform(get("/api/agendamentos?data=" + AMANHA)
                        .header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void editarMantendoOProprioHorarioNaoConflitaConsigoMesmo() throws Exception {
        String id = criarAgendamento(AMANHA, LocalTime.of(9, 0), 60);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("clienteId", clienteId.toString());
        body.put("data", AMANHA.toString());
        body.put("hora", "09:00:00");
        body.put("duracao", 90);
        body.put("tipoTerapia", "Liberacao Miofascial");

        mockMvc.perform(put("/api/agendamentos/" + id)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.duracao").value(90));
    }

    @Test
    void sessaoConcluidaNaoPodeMaisSerEditada() throws Exception {
        String id = criarAgendamento(AMANHA.minusDays(4), LocalTime.of(9, 0), 60);
        concluir(id);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("clienteId", clienteId.toString());
        body.put("data", AMANHA.minusDays(4).toString());
        body.put("hora", "11:00:00");
        body.put("duracao", 60);
        body.put("tipoTerapia", "Outra terapia");

        mockMvc.perform(put("/api/agendamentos/" + id)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void agendarParaClienteInativoRetorna422() throws Exception {
        mockMvc.perform(patch("/api/clientes/" + clienteId + "/situacao")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ativo\":false}"))
                .andExpect(status().isOk());

        tentarCriar(AMANHA, LocalTime.of(15, 0), 60)
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void vistaMensalRetornaSomenteOsDiasDoIntervalo() throws Exception {
        criarAgendamento(AMANHA, LocalTime.of(9, 0), 60);
        criarAgendamento(AMANHA.plusMonths(2), LocalTime.of(9, 0), 60);

        LocalDate primeiroDia = AMANHA.withDayOfMonth(1);
        LocalDate ultimoDia = AMANHA.withDayOfMonth(AMANHA.lengthOfMonth());

        mockMvc.perform(get("/api/agendamentos?inicio=" + primeiroDia + "&fim=" + ultimoDia)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].data").value(AMANHA.toString()));
    }

    @Test
    void intervaloInvertidoRetorna422() throws Exception {
        mockMvc.perform(get("/api/agendamentos?inicio=" + AMANHA + "&fim=" + AMANHA.minusDays(5))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnprocessableEntity());
    }

    // -- helpers --------------------------------------------------------------

    private org.springframework.test.web.servlet.ResultActions tentarCriar(
            LocalDate data, LocalTime hora, int duracao) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("clienteId", clienteId.toString());
        body.put("data", data.toString());
        body.put("hora", hora.toString());
        body.put("duracao", duracao);
        body.put("tipoTerapia", "Liberacao Miofascial");

        return mockMvc.perform(post("/api/agendamentos")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)));
    }
}
