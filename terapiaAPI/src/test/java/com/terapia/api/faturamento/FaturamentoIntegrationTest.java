package com.terapia.api.faturamento;

import com.terapia.api.support.CenarioBase;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Testes de integracao do Faturamento (pacotes e lancamentos).
 *
 * O foco e o que quebra dinheiro: cobranca duplicada, consumo indevido de
 * pacote, valores do resumo mensal e exclusao que deixa registro orfao.
 */
class FaturamentoIntegrationTest extends CenarioBase {

    @Autowired LancamentoRepository lancamentoRepository;
    @Autowired PacoteRepository pacoteRepository;

    // Todas as sessoes do cenario caem no mesmo mes para o resumo ser previsivel.
    // Sempre no mes anterior e no mesmo mes entre si: concluir exige sessao que ja comecou,
    // e dois dias "recentes" cruzariam a virada do mes em alguns dias do calendario.
    private static final LocalDate DIA_1 = LocalDate.now().minusMonths(1).withDayOfMonth(10);
    private static final LocalDate DIA_2 = DIA_1.plusDays(1);
    private static final LocalTime HORA_09 = LocalTime.of(9, 0);
    private static final LocalTime HORA_14 = LocalTime.of(14, 0);

    @BeforeEach
    void setUp() throws Exception {
        prepararCenario();
    }

    // -- lancamentos avulsos --------------------------------------------------

    @Test
    void registrarLancamentoDeSessaoConcluidaRetorna201() throws Exception {
        String agendamentoId = criarAgendamentoConcluido(DIA_1, HORA_09);

        mockMvc.perform(post("/api/lancamentos")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(lancamentoAvulso(agendamentoId, "200.00", "PAGO")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.valor").value(200.00))
                .andExpect(jsonPath("$.tipo").value("AVULSO"))
                .andExpect(jsonPath("$.status").value("PAGO"))
                // O cliente vem da sessao, nao do corpo da requisicao.
                .andExpect(jsonPath("$.clienteId").value(clienteId.toString()))
                .andExpect(jsonPath("$.data").value(DIA_1.toString()));
    }

    @Test
    void lancamentoDeSessaoAindaAgendadaRetorna422() throws Exception {
        String agendamentoId = criarAgendamento(DIA_1, HORA_09, 60);

        mockMvc.perform(post("/api/lancamentos")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(lancamentoAvulso(agendamentoId, "200.00", "PAGO")))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void segundoLancamentoParaMesmaSessaoRetorna409() throws Exception {
        String agendamentoId = criarAgendamentoConcluido(DIA_1, HORA_09);
        criarLancamentoAvulso(agendamentoId, "200.00", "PAGO");

        mockMvc.perform(post("/api/lancamentos")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(lancamentoAvulso(agendamentoId, "200.00", "PAGO")))
                .andExpect(status().isConflict());

        // E continua existindo exatamente um lancamento para a sessao.
        mockMvc.perform(get("/api/lancamentos")
                        .header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void valorNegativoRetorna400() throws Exception {
        String agendamentoId = criarAgendamentoConcluido(DIA_1, HORA_09);

        mockMvc.perform(post("/api/lancamentos")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(lancamentoAvulso(agendamentoId, "-10.00", "PAGO")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("DADOS_INVALIDOS"));
    }

    @Test
    void marcarComoPagoAlteraApenasOStatus() throws Exception {
        String agendamentoId = criarAgendamentoConcluido(DIA_1, HORA_09);
        String lancamentoId = criarLancamentoAvulso(agendamentoId, "180.00", "PENDENTE");

        mockMvc.perform(patch("/api/lancamentos/" + lancamentoId + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"PAGO\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAGO"))
                .andExpect(jsonPath("$.valor").value(180.00));
    }

    // -- competencia e data de pagamento (README: "O lancamento guarda a data da sessao") --

    /**
     * Exemplo real que motivou a decisao: uma sessao de ha 60 dias, paga hoje.
     * A regra do produto e por COMPETENCIA: o valor pertence ao mes do
     * atendimento, nao ao mes em que foi marcado como pago. O faturamento de
     * hoje nao cresce por um pagamento atrasado; o do mes da sessao sim.
     */
    @Test
    void pagamentoAtrasadoContaNoMesDaSessaoENaoNoMesDoPagamento() throws Exception {
        LocalDate diaDaSessao = LocalDate.now().minusDays(60);
        String sessao = criarAgendamentoConcluido(diaDaSessao, HORA_09);
        String lancamento = criarLancamentoAvulso(sessao, "250.00", "PENDENTE");

        mockMvc.perform(get("/api/faturamento/resumo?mes=" + YearMonth.from(diaDaSessao))
                        .header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.aReceber").value(250.00))
                .andExpect(jsonPath("$.recebido").value(0));

        mockMvc.perform(patch("/api/lancamentos/" + lancamento + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"PAGO\"}"))
                .andExpect(status().isOk());

        // O pagamento (hoje) NAO move o valor para o mes atual...
        YearMonth mesDoPagamento = YearMonth.from(LocalDate.now());
        mockMvc.perform(get("/api/faturamento/resumo?mes=" + mesDoPagamento)
                        .header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.recebido").value(0));
        // ...ele continua no mes da sessao, agora como recebido.
        mockMvc.perform(get("/api/faturamento/resumo?mes=" + YearMonth.from(diaDaSessao))
                        .header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.recebido").value(250.00))
                .andExpect(jsonPath("$.aReceber").value(0));
    }

    @Test
    void marcarComoPagoRegistraQuandoEDesmarcarLimpa() throws Exception {
        String sessao = criarAgendamentoConcluido(DIA_1, HORA_09);
        String lancamento = criarLancamentoAvulso(sessao, "180.00", "PENDENTE");

        mockMvc.perform(get("/api/lancamentos/" + lancamento).header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.pagoEm").isEmpty());

        mockMvc.perform(patch("/api/lancamentos/" + lancamento + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"PAGO\"}"))
                .andExpect(jsonPath("$.pagoEm").value(LocalDate.now().toString()));

        mockMvc.perform(patch("/api/lancamentos/" + lancamento + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"PENDENTE\"}"))
                .andExpect(jsonPath("$.pagoEm").isEmpty());
    }

    @Test
    void lancamentoCriadoJaPagoRegistraAData() throws Exception {
        String sessao = criarAgendamentoConcluido(DIA_1, HORA_09);
        String lancamento = criarLancamentoAvulso(sessao, "180.00", "PAGO");

        mockMvc.perform(get("/api/lancamentos/" + lancamento).header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.pagoEm").value(LocalDate.now().toString()));
    }

    // -- pacotes --------------------------------------------------------------

    @Test
    void criarPacoteRetorna201ComSaldoInicial() throws Exception {
        mockMvc.perform(post("/api/pacotes")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(pacote(10, "1800.00")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalSessoes").value(10))
                .andExpect(jsonPath("$.sessoesRealizadas").value(0))
                .andExpect(jsonPath("$.sessoesRestantes").value(10))
                .andExpect(jsonPath("$.ativo").value(true));
    }

    @Test
    void segundoPacoteAtivoParaMesmoClienteRetorna409() throws Exception {
        criarPacote(10, "1800.00");

        mockMvc.perform(post("/api/pacotes")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(pacote(5, "900.00")))
                .andExpect(status().isConflict());
    }

    @Test
    void lancamentoDeTipoPacoteConsomeUmaSessao() throws Exception {
        String pacoteId = criarPacote(3, "600.00");
        String agendamentoId = criarAgendamentoConcluido(DIA_1, HORA_09);

        mockMvc.perform(post("/api/lancamentos")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(lancamentoPacote(agendamentoId, "200.00")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tipo").value("PACOTE"))
                .andExpect(jsonPath("$.pacoteId").value(pacoteId))
                .andExpect(jsonPath("$.posicaoNoPacote").value("1/3"));

        mockMvc.perform(get("/api/pacotes/" + pacoteId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.sessoesRealizadas").value(1))
                .andExpect(jsonPath("$.sessoesRestantes").value(2));
    }

    /**
     * Cada sessao do pacote mostra a propria posicao ("1/3", "2/3"), e nao o
     * total consumido ate agora — que faria todas as linhas do mesmo pacote
     * exibirem o mesmo numero na tela de faturamento.
     */
    @Test
    void cadaLancamentoDoPacoteMostraASuaPosicao() throws Exception {
        criarPacote(3, "600.00");
        criarLancamentoPacote(criarAgendamentoConcluido(DIA_1, HORA_09), "200.00");
        criarLancamentoPacote(criarAgendamentoConcluido(DIA_1, HORA_14), "200.00");

        // A listagem vem da sessao mais recente para a mais antiga.
        mockMvc.perform(get("/api/lancamentos")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].posicaoNoPacote").value("2/3"))
                .andExpect(jsonPath("$[1].posicaoNoPacote").value("1/3"));
    }

    @Test
    void lancamentoAvulsoNaoTemPosicaoNoPacote() throws Exception {
        criarLancamentoAvulso(criarAgendamentoConcluido(DIA_1, HORA_09), "300.00", "PAGO");

        mockMvc.perform(get("/api/lancamentos")
                        .header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$[0].posicaoNoPacote").doesNotExist())
                .andExpect(jsonPath("$[0].pacoteId").doesNotExist());
    }

    @Test
    void lancamentoDeTipoPacoteSemPacoteAtivoRetorna409() throws Exception {
        String agendamentoId = criarAgendamentoConcluido(DIA_1, HORA_09);

        mockMvc.perform(post("/api/lancamentos")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(lancamentoPacote(agendamentoId, "200.00")))
                .andExpect(status().isConflict());
    }

    @Test
    void pacoteEncerraSozinhoAoConsumirAUltimaSessao() throws Exception {
        String pacoteId = criarPacote(2, "400.00");
        criarLancamentoPacote(criarAgendamentoConcluido(DIA_1, HORA_09), "200.00");
        criarLancamentoPacote(criarAgendamentoConcluido(DIA_1, HORA_14), "200.00");

        mockMvc.perform(get("/api/pacotes/" + pacoteId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.sessoesRealizadas").value(2))
                .andExpect(jsonPath("$.ativo").value(false));

        // Sem pacote ativo, uma terceira sessao nao pode mais ser lancada como pacote.
        mockMvc.perform(post("/api/lancamentos")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(lancamentoPacote(criarAgendamentoConcluido(DIA_2, HORA_09), "200.00")))
                .andExpect(status().isConflict());
    }

    @Test
    void excluirLancamentoDevolveASessaoAoPacote() throws Exception {
        String pacoteId = criarPacote(3, "600.00");
        String agendamentoId = criarAgendamentoConcluido(DIA_1, HORA_09);
        String lancamentoId = criarLancamentoPacote(agendamentoId, "200.00");

        mockMvc.perform(delete("/api/lancamentos/" + lancamentoId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/pacotes/" + pacoteId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.sessoesRealizadas").value(0))
                .andExpect(jsonPath("$.sessoesRestantes").value(3));
    }

    @Test
    void excluirLancamentoReabrePacoteEncerradoPorCompletude() throws Exception {
        String pacoteId = criarPacote(1, "200.00");
        String agendamentoId = criarAgendamentoConcluido(DIA_1, HORA_09);
        String lancamentoId = criarLancamentoPacote(agendamentoId, "200.00");

        mockMvc.perform(get("/api/pacotes/" + pacoteId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.ativo").value(false));

        mockMvc.perform(delete("/api/lancamentos/" + lancamentoId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/pacotes/" + pacoteId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.ativo").value(true))
                .andExpect(jsonPath("$.sessoesRealizadas").value(0));
    }

    @Test
    void pacoteComSessoesUtilizadasNaoPodeSerExcluido() throws Exception {
        String pacoteId = criarPacote(3, "600.00");
        criarLancamentoPacote(criarAgendamentoConcluido(DIA_1, HORA_09), "200.00");

        mockMvc.perform(delete("/api/pacotes/" + pacoteId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isConflict());
    }

    @Test
    void reduzirTotalAbaixoDoJaUtilizadoRetorna409() throws Exception {
        String pacoteId = criarPacote(3, "600.00");
        criarLancamentoPacote(criarAgendamentoConcluido(DIA_1, HORA_09), "200.00");
        criarLancamentoPacote(criarAgendamentoConcluido(DIA_1, HORA_14), "200.00");

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("totalSessoes", 1);
        body.put("valorTotal", "200.00");

        mockMvc.perform(put("/api/pacotes/" + pacoteId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isConflict());
    }

    // -- resumo mensal --------------------------------------------------------

    @Test
    void resumoMensalSomaRecebidoEAReceberSeparadamente() throws Exception {
        criarLancamentoAvulso(criarAgendamentoConcluido(DIA_1, HORA_09), "200.00", "PAGO");
        criarLancamentoAvulso(criarAgendamentoConcluido(DIA_1, HORA_14), "300.50", "PAGO");
        criarLancamentoAvulso(criarAgendamentoConcluido(DIA_2, HORA_09), "180.00", "PENDENTE");

        YearMonth mes = YearMonth.from(DIA_1);

        mockMvc.perform(get("/api/faturamento/resumo?mes=" + mes)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recebido").value(500.50))
                .andExpect(jsonPath("$.sessoesPagas").value(2))
                .andExpect(jsonPath("$.aReceber").value(180.00))
                .andExpect(jsonPath("$.sessoesPendentes").value(1))
                .andExpect(jsonPath("$.sessoesRealizadas").value(3));
    }

    @Test
    void mesSemLancamentosRetornaZeroENaoNulo() throws Exception {
        mockMvc.perform(get("/api/faturamento/resumo?mes=2020-01")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recebido").value(0))
                .andExpect(jsonPath("$.aReceber").value(0))
                .andExpect(jsonPath("$.sessoesRealizadas").value(0))
                .andExpect(jsonPath("$.pacotesEmAndamento.length()").value(0));
    }

    @Test
    void lancamentoDeOutroMesNaoEntraNoResumo() throws Exception {
        criarLancamentoAvulso(criarAgendamentoConcluido(DIA_1, HORA_09), "200.00", "PAGO");

        YearMonth outroMes = YearMonth.from(DIA_1).plusMonths(6);

        mockMvc.perform(get("/api/faturamento/resumo?mes=" + outroMes)
                        .header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.recebido").value(0));
    }

    // -- autorizacao ----------------------------------------------------------

    @Test
    void semTokenNenhumDadoFinanceiroEhExposto() throws Exception {
        mockMvc.perform(get("/api/faturamento/resumo")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/lancamentos")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/pacotes")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/pacotes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(pacote(1, "100.00")))
                .andExpect(status().isUnauthorized());
    }

    // -- helpers --------------------------------------------------------------

    private String lancamentoAvulso(String agendamentoId, String valor, String status) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("agendamentoId", agendamentoId);
        body.put("valor", valor);
        body.put("formaPagamento", "PIX");
        body.put("tipo", "AVULSO");
        body.put("status", status);
        return objectMapper.writeValueAsString(body);
    }

    private String lancamentoPacote(String agendamentoId, String valor) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("agendamentoId", agendamentoId);
        body.put("valor", valor);
        body.put("formaPagamento", "PIX");
        body.put("tipo", "PACOTE");
        body.put("status", "PAGO");
        return objectMapper.writeValueAsString(body);
    }

    private String pacote(int totalSessoes, String valorTotal) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("clienteId", clienteId.toString());
        body.put("totalSessoes", totalSessoes);
        body.put("valorTotal", valorTotal);
        body.put("descricao", "Liberacao Miofascial");
        return objectMapper.writeValueAsString(body);
    }

    private String criarPacote(int totalSessoes, String valorTotal) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/pacotes")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(pacote(totalSessoes, valorTotal)))
                .andExpect(status().isCreated()).andReturn();
        return json(result).get("id").asText();
    }

    private String criarLancamentoAvulso(String agendamentoId, String valor, String status)
            throws Exception {
        MvcResult result = mockMvc.perform(post("/api/lancamentos")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(lancamentoAvulso(agendamentoId, valor, status)))
                .andExpect(status().isCreated()).andReturn();
        return json(result).get("id").asText();
    }

    private String criarLancamentoPacote(String agendamentoId, String valor) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/lancamentos")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(lancamentoPacote(agendamentoId, valor)))
                .andExpect(status().isCreated()).andReturn();
        return json(result).get("id").asText();
    }
}
