package com.terapia.api.planos;

import com.terapia.api.support.CenarioBase;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Plano terapeutico, dashboard e assistencia por IA.
 *
 * Os tres andam juntos aqui porque compartilham a mesma regra de produto: a
 * IA sugere, a terapeuta decide — e nenhuma tela pode quebrar quando a IA
 * esta indisponivel (que e exatamente a configuracao dos testes: sem chave).
 */
class PlanoIaDashboardIntegrationTest extends CenarioBase {

    private static final LocalDate AMANHA = LocalDate.now().plusDays(1);
    private static final LocalDate HOJE = LocalDate.now();

    @BeforeEach
    void setUp() throws Exception {
        prepararCenario();
    }

    // -- plano terapeutico ----------------------------------------------------

    @Test
    void criarPlanoRetorna201ComOrigemManualPorPadrao() throws Exception {
        mockMvc.perform(post("/api/clientes/" + clienteId + "/planos")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(plano("Dores cronicas no trapezio", 6, null)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.queixaPrincipal").value("Dores cronicas no trapezio"))
                .andExpect(jsonPath("$.nivelDor").value(6))
                .andExpect(jsonPath("$.origem").value("MANUAL"));
    }

    @Test
    void planoSalvoAPartirDeSugestaoRegistraAOrigem() throws Exception {
        mockMvc.perform(post("/api/clientes/" + clienteId + "/planos")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(plano("Tensao cervical", 4, "SUGESTAO_IA_REVISADA")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.origem").value("SUGESTAO_IA_REVISADA"));
    }

    @Test
    void nivelDorForaDaEscalaRetorna400() throws Exception {
        mockMvc.perform(post("/api/clientes/" + clienteId + "/planos")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(plano("Queixa", 11, null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("DADOS_INVALIDOS"));
    }

    @Test
    void planoVigenteEhOMaisRecenteEHistoricoPreservaAnteriores() throws Exception {
        criarPlano("Primeira avaliacao", 8);
        criarPlano("Reavaliacao apos um mes", 4);

        mockMvc.perform(get("/api/clientes/" + clienteId + "/planos/vigente")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.queixaPrincipal").value("Reavaliacao apos um mes"));

        mockMvc.perform(get("/api/clientes/" + clienteId + "/planos")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void clienteSemPlanoRetorna204ENaoErro() throws Exception {
        mockMvc.perform(get("/api/clientes/" + clienteId + "/planos/vigente")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
    }

    @Test
    void atualizarPlanoAlteraORegistro() throws Exception {
        String planoId = criarPlano("Queixa inicial", 7);

        mockMvc.perform(put("/api/planos/" + planoId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(plano("Queixa ajustada", 5, null)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.queixaPrincipal").value("Queixa ajustada"))
                .andExpect(jsonPath("$.nivelDor").value(5));
    }

    // -- IA -------------------------------------------------------------------

    @Test
    void statusDaIaInformaIndisponivelSemChaveConfigurada() throws Exception {
        mockMvc.perform(get("/api/ia/status")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.disponivel").value(false))
                .andExpect(jsonPath("$.motivo").isNotEmpty());
    }

    @Test
    void sugestaoSemIaConfiguradaRetorna503ENaoQuebraOSistema() throws Exception {
        mockMvc.perform(post("/api/ia/sugestoes/tecnicas")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"queixa\":\"Dores no trapezio\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("IA_INDISPONIVEL"));

        // O resto da aplicacao continua respondendo normalmente.
        mockMvc.perform(get("/api/clientes")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void sugestaoSemQueixaRetorna400() throws Exception {
        mockMvc.perform(post("/api/ia/sugestoes/tecnicas")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"queixa\":\"\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void endpointsDeIaExigemAutenticacao() throws Exception {
        mockMvc.perform(get("/api/ia/status")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/ia/sugestoes/tecnicas")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"queixa\":\"Dor\"}"))
                .andExpect(status().isUnauthorized());
    }

    // -- dashboard ------------------------------------------------------------

    @Test
    void dashboardSeparaSessoesDeHojeDosProximosAtendimentos() throws Exception {
        // Duracao curta de proposito: o dashboard agrupa por data, nao por hora
        // (ver DashboardService.montar), entao nem a hora nem a duracao importam
        // para o teste — so precisam caber no que resta do dia de hoje.
        int duracao = 5;
        criarAgendamento(HOJE, horaAindaHojeMasNoFuturo(duracao), duracao);
        criarAgendamento(AMANHA, LocalTime.of(9, 0), 60);

        mockMvc.perform(get("/api/dashboard")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hoje").value(HOJE.toString()))
                .andExpect(jsonPath("$.sessoesDeHoje.length()").value(1))
                .andExpect(jsonPath("$.proximosAtendimentos.length()").value(1))
                .andExpect(jsonPath("$.proximosAtendimentos[0].data").value(AMANHA.toString()))
                .andExpect(jsonPath("$.clientesAtivos").value(1));
    }

    /**
     * Um horario de hoje que esta, ao mesmo tempo, estritamente no futuro
     * (valida em validarDataHoraFutura) e dentro do dia para a duracao pedida
     * (nao ultrapassa a meia-noite — validarSemSobreposicao). Calculado em
     * segundos-desde-a-meia-noite, nunca com LocalTime.plusHours/plusMinutes:
     * como LocalTime e ciclico, somar horas perto da meia-noite pode dar a
     * volta e produzir um horario "de hoje" que na verdade ja passou —
     * exatamente o bug que este metodo substitui.
     */
    private static LocalTime horaAindaHojeMasNoFuturo(int duracaoMinutos) {
        int agora = LocalTime.now().toSecondOfDay();
        // Ultimo segundo em que uma sessao com esta duracao ainda pode comecar
        // sem cruzar a meia-noite.
        int limiteDoDia = (24 * 60 - duracaoMinutos) * 60;
        // Duas horas de folga sobre agora, sem nunca ultrapassar o limite do dia.
        int alvo = Math.min(agora + 2 * 60 * 60, limiteDoDia);
        // Se a folga de duas horas nao coube (fim de dia perto demais), usa o
        // ultimo instante disponivel mesmo assim: e o melhor que a duracao
        // pedida permite, e so deixa de ser "no futuro" nos ultimos segundos
        // literais do dia — janela irrelevante para uma suite de testes.
        if (alvo <= agora) {
            alvo = limiteDoDia;
        }
        return LocalTime.ofSecondOfDay(Math.max(0, Math.min(alvo, 86399)));
    }

    @Test
    void dashboardContaSessoesConcluidasSemProntuario() throws Exception {
        String id = criarAgendamento(HOJE.minusDays(3), LocalTime.of(9, 0), 60);
        concluir(id);

        mockMvc.perform(get("/api/dashboard")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.prontuariosPendentes").value(1))
                // A lista aponta qual sessao registrar, nao so quantas faltam.
                .andExpect(jsonPath("$.sessoesSemProntuario.length()").value(1))
                .andExpect(jsonPath("$.sessoesSemProntuario[0].id").value(id))
                .andExpect(jsonPath("$.sessoesSemProntuario[0].nomeCliente").isNotEmpty());
    }

    @Test
    void sessaoComProntuarioSaiDaListaDePendentes() throws Exception {
        String id = criarAgendamento(HOJE.minusDays(3), LocalTime.of(9, 0), 60);
        concluir(id);

        mockMvc.perform(post("/api/prontuarios")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"agendamentoId\":\"" + id + "\",\"dados\":{\"queixaPaciente\":\"Cervical\"}}"))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/dashboard")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.prontuariosPendentes").value(0))
                .andExpect(jsonPath("$.sessoesSemProntuario.length()").value(0));
    }

    @Test
    void dashboardVazioRetornaListasVaziasENaoErro() throws Exception {
        mockMvc.perform(get("/api/dashboard")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sessoesDeHoje.length()").value(0))
                .andExpect(jsonPath("$.proximosAtendimentos.length()").value(0));
    }

    @Test
    void dashboardExigeAutenticacao() throws Exception {
        mockMvc.perform(get("/api/dashboard")).andExpect(status().isUnauthorized());
    }

    // -- helpers --------------------------------------------------------------

    private String plano(String queixa, int nivelDor, String origem) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("queixaPrincipal", queixa);
        body.put("nivelDor", nivelDor);
        body.put("frequenciaRecomendada", "1x por semana");
        body.put("terapiaIndicada", "Liberacao Miofascial");
        body.put("metas", "Reducao das dores cervicais");
        body.put("planoTexto", "Iniciar com 4 sessoes focadas em trapezio e cervical.");
        if (origem != null) {
            body.put("origem", origem);
        }
        return objectMapper.writeValueAsString(body);
    }

    private String criarPlano(String queixa, int nivelDor) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/clientes/" + clienteId + "/planos")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(plano(queixa, nivelDor, null)))
                .andExpect(status().isCreated()).andReturn();
        return json(result).get("id").asText();
    }
}
