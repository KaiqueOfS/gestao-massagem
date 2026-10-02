package com.terapia.api.clientes;

import com.terapia.api.support.CenarioBase;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * "Excluir cliente" apaga de fato so quem nao tem historico. Com historico —
 * sessao, plano terapeutico ou pacote — o cadastro e inativado e tudo o que
 * foi registrado continua acessivel.
 *
 * O caso que estes testes fecham: a regra olhava so para agendamentos. Um
 * cliente com plano ou pacote, mas sem sessao, caia no DELETE fisico, a FK
 * recusava e a terapeuta recebia um 409 generico ("conflita com um dado ja
 * existente") sem saber o que fazer.
 */
class ExclusaoDeClienteIntegrationTest extends CenarioBase {

    @BeforeEach
    void setUp() throws Exception {
        prepararCenario();
    }

    @Test
    void semHistoricoOClienteEhExcluido() throws Exception {
        excluir()
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultado").value("EXCLUIDO"));

        mockMvc.perform(get("/api/clientes/" + clienteId).header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    @Test
    void comAgendamentoOClienteEhInativado() throws Exception {
        criarAgendamento(LocalDate.now().plusDays(3), LocalTime.of(10, 0), 60);

        excluirEsperandoInativacao();
    }

    @Test
    void comPlanoTerapeuticoOClienteEhInativadoEOPlanoPreservado() throws Exception {
        criarPlano();

        excluirEsperandoInativacao();

        mockMvc.perform(get("/api/clientes/" + clienteId + "/planos").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void comPacoteOClienteEhInativadoEOPacotePreservado() throws Exception {
        criarPacote();

        excluirEsperandoInativacao();

        mockMvc.perform(get("/api/clientes/" + clienteId + "/pacotes").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void comHistoricoCompletoNadaEhApagado() throws Exception {
        criarPlano();
        criarPacote();
        String sessao = criarAgendamentoConcluido(LocalDate.now().minusDays(2), LocalTime.of(9, 0));
        mockMvc.perform(post("/api/prontuarios")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "agendamentoId", sessao,
                                "dados", Map.of("relatoTerapeuta", "Sessao ficticia de teste.")))))
                .andExpect(status().isCreated());

        excluirEsperandoInativacao();

        mockMvc.perform(get("/api/clientes/" + clienteId + "/prontuarios").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));
        mockMvc.perform(get("/api/clientes/" + clienteId + "/planos").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$", hasSize(1)));
        mockMvc.perform(get("/api/clientes/" + clienteId + "/pacotes").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void excluirDeNovoUmClienteJaInativadoContinuaInativado() throws Exception {
        criarPlano();
        excluirEsperandoInativacao();

        excluirEsperandoInativacao();
    }

    private void excluirEsperandoInativacao() throws Exception {
        excluir()
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultado").value("INATIVADO"))
                .andExpect(jsonPath("$.mensagem", containsString("histórico")));

        mockMvc.perform(get("/api/clientes/" + clienteId).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ativo").value(false));
    }

    private ResultActions excluir() throws Exception {
        return mockMvc.perform(delete("/api/clientes/" + clienteId).header("Authorization", "Bearer " + token));
    }

    private void criarPlano() throws Exception {
        mockMvc.perform(post("/api/clientes/" + clienteId + "/planos")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "queixaPrincipal", "Queixa ficticia de teste",
                                "nivelDor", 4))))
                .andExpect(status().isCreated());
    }

    private void criarPacote() throws Exception {
        mockMvc.perform(post("/api/pacotes")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "clienteId", clienteId.toString(),
                                "totalSessoes", 5,
                                "valorTotal", 500))))
                .andExpect(status().isCreated());
    }
}
