package com.terapia.api.agendamentos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.terapia.api.support.CenarioBase;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Concorrencia de verdade: as requisicoes sao disparadas por threads liberadas
 * ao mesmo tempo por uma barreira, cada uma com a propria transacao e conexao.
 * Os testes sequenciais ("envia duas vezes em fila") nao provam nada aqui: o
 * segundo envio ja encontra o primeiro gravado e e recusado pela checagem do
 * servico, sem nunca exercitar a protecao do banco.
 *
 * O que estes testes fecham: a checagem de sobreposicao roda em memoria e passa
 * para as duas requisicoes; quem garante uma unica sessao por intervalo e a
 * restricao de exclusao da migration V15.
 */
class ConcorrenciaDeAgendamentoTest extends CenarioBase {

    private static final int RODADAS = 6;

    @BeforeEach
    void setUp() throws Exception {
        prepararCenario();
    }

    @Test
    void sessoesComIntervalosQueSeSobrepoemGravamSoUma() throws Exception {
        for (int rodada = 0; rodada < RODADAS; rodada++) {
            LocalDate dia = LocalDate.now().plusDays(30 + rodada);

            // 11:00-12:00 e 11:30-12:30: inicios diferentes, intervalos que se cruzam.
            List<Integer> status = disparar(
                    () -> criarAgendamentoStatus(dia, LocalTime.of(11, 0), 60),
                    () -> criarAgendamentoStatus(dia, LocalTime.of(11, 30), 60));

            assertThat(status).as("rodada %d: %s", rodada, status).containsExactlyInAnyOrder(201, 409);
            assertThat(contarDoDia(dia)).as("sessoes gravadas na rodada %d", rodada).isEqualTo(1);
        }
    }

    @Test
    void sessoesNoMesmoHorarioGravamSoUma() throws Exception {
        for (int rodada = 0; rodada < RODADAS; rodada++) {
            LocalDate dia = LocalDate.now().plusDays(60 + rodada);

            List<Callable<Integer>> tentativas = new ArrayList<>();
            for (int i = 0; i < 6; i++) {
                tentativas.add(() -> criarAgendamentoStatus(dia, LocalTime.of(8, 0), 60));
            }
            List<Integer> status = disparar(tentativas);

            assertThat(status.stream().filter(s -> s == 201).count()).as("rodada %d", rodada).isEqualTo(1);
            assertThat(status.stream().filter(s -> s == 409).count()).as("rodada %d", rodada).isEqualTo(5);
            assertThat(contarDoDia(dia)).isEqualTo(1);
        }
    }

    @Test
    void sessoesQueApenasSeEncostamConvivem() throws Exception {
        LocalDate dia = LocalDate.now().plusDays(90);

        // 09:00-10:00 e 10:00-11:00: o intervalo e semiaberto, nao ha conflito.
        List<Integer> status = disparar(
                () -> criarAgendamentoStatus(dia, LocalTime.of(9, 0), 60),
                () -> criarAgendamentoStatus(dia, LocalTime.of(10, 0), 60));

        assertThat(status).containsExactly(201, 201);
        assertThat(contarDoDia(dia)).isEqualTo(2);
    }

    @Test
    void quemPerdeACorridaRecebeMensagemDeConflitoDeHorario() throws Exception {
        LocalDate dia = LocalDate.now().plusDays(120);

        List<MvcResult> resultados = dispararResultados(
                () -> criarAgendamentoResultado(dia, LocalTime.of(15, 0), 60),
                () -> criarAgendamentoResultado(dia, LocalTime.of(15, 30), 60));

        MvcResult perdedor = resultados.stream()
                .filter(r -> r.getResponse().getStatus() == 409).findFirst().orElseThrow();
        // A mensagem diz o que aconteceu; nao e o generico "conflita com um dado ja existente".
        assertThat(perdedor.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8))
                .contains("Conflito de horário");
    }

    /**
     * A restricao do banco (V15) e a segunda defesa: vale mesmo para quem
     * escreve sem passar pelo servico (outro caminho de codigo, um script).
     * Aqui o servico e deliberadamente contornado.
     */
    @Test
    void restricaoDoBancoBarraSobreposicaoMesmoSemPassarPeloServico() {
        var cliente = clienteRepository.findById(clienteId).orElseThrow();
        LocalDate dia = LocalDate.now().plusDays(150);
        agendamentoRepository.saveAndFlush(new Agendamento(cliente, dia, LocalTime.of(9, 0), 60,
                "A", StatusAgendamento.AGENDADO));

        org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                agendamentoRepository.saveAndFlush(new Agendamento(cliente, dia, LocalTime.of(9, 30), 60,
                        "B", StatusAgendamento.AGENDADO)))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class)
                .hasStackTraceContaining("ex_agendamentos_sem_sobreposicao");

        // Encostar e cancelar continuam permitidos.
        agendamentoRepository.saveAndFlush(new Agendamento(cliente, dia, LocalTime.of(10, 0), 60,
                "C", StatusAgendamento.AGENDADO));
        agendamentoRepository.saveAndFlush(new Agendamento(cliente, dia, LocalTime.of(10, 30), 60,
                "D", StatusAgendamento.CANCELADO));
    }

    @Test
    void lancamentosSimultaneosParaAMesmaSessaoGravamSoUm() throws Exception {
        for (int rodada = 0; rodada < RODADAS; rodada++) {
            String sessao = criarAgendamentoConcluido(
                    LocalDate.now().minusDays(10 + rodada), LocalTime.of(10, 0));

            List<Callable<Integer>> tentativas = new ArrayList<>();
            for (int i = 0; i < 6; i++) {
                tentativas.add(() -> criarLancamentoStatus(sessao));
            }
            List<Integer> status = disparar(tentativas);

            assertThat(status.stream().filter(s -> s == 201).count()).as("rodada %d", rodada).isEqualTo(1);
            assertThat(status.stream().filter(s -> s == 409).count()).as("rodada %d", rodada).isEqualTo(5);
        }
    }

    // -------------------------------------------------------------------------

    @SafeVarargs
    private List<Integer> disparar(Callable<Integer>... tarefas) throws Exception {
        return disparar(List.of(tarefas));
    }

    private List<Integer> disparar(List<Callable<Integer>> tarefas) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tarefas.size());
        CyclicBarrier largada = new CyclicBarrier(tarefas.size());
        try {
            List<Future<Integer>> futuros = new ArrayList<>();
            for (Callable<Integer> tarefa : tarefas) {
                futuros.add(pool.submit(() -> {
                    largada.await();
                    return tarefa.call();
                }));
            }
            List<Integer> status = new ArrayList<>();
            for (Future<Integer> futuro : futuros) {
                status.add(futuro.get());
            }
            return status;
        } finally {
            pool.shutdownNow();
        }
    }

    @SafeVarargs
    private List<MvcResult> dispararResultados(Callable<MvcResult>... tarefas) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tarefas.length);
        CyclicBarrier largada = new CyclicBarrier(tarefas.length);
        try {
            List<Future<MvcResult>> futuros = new ArrayList<>();
            for (Callable<MvcResult> tarefa : tarefas) {
                futuros.add(pool.submit(() -> {
                    largada.await();
                    return tarefa.call();
                }));
            }
            List<MvcResult> resultados = new ArrayList<>();
            for (Future<MvcResult> futuro : futuros) {
                resultados.add(futuro.get());
            }
            return resultados;
        } finally {
            pool.shutdownNow();
        }
    }

    private int criarAgendamentoStatus(LocalDate data, LocalTime hora, int duracao) throws Exception {
        return criarAgendamentoResultado(data, hora, duracao).getResponse().getStatus();
    }

    private MvcResult criarAgendamentoResultado(LocalDate data, LocalTime hora, int duracao) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("clienteId", clienteId.toString());
        body.put("data", data.toString());
        body.put("hora", hora.toString());
        body.put("duracao", duracao);
        body.put("tipoTerapia", "Concorrencia");
        return mockMvc.perform(post("/api/agendamentos")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andReturn();
    }

    private int criarLancamentoStatus(String agendamentoId) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("agendamentoId", agendamentoId);
        body.put("valor", 100);
        body.put("formaPagamento", "PIX");
        body.put("status", "PENDENTE");
        body.put("tipo", "AVULSO");
        return mockMvc.perform(post("/api/lancamentos")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andReturn().getResponse().getStatus();
    }

    private int contarDoDia(LocalDate dia) throws Exception {
        MvcResult r = mockMvc.perform(get("/api/agendamentos?inicio=" + dia + "&fim=" + dia)
                        .header("Authorization", "Bearer " + token))
                .andReturn();
        return json(r).size();
    }
}
