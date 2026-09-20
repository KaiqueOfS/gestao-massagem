package com.terapia.api.faturamento;

import com.terapia.api.agendamentos.Agendamento;
import com.terapia.api.agendamentos.AgendamentoRepository;
import com.terapia.api.agendamentos.AgendamentoService;
import com.terapia.api.agendamentos.StatusAgendamento;
import com.terapia.api.common.exception.OperacaoInvalidaException;
import com.terapia.api.common.exception.RecursoNaoEncontradoException;
import com.terapia.api.common.exception.RegraDeNegocioException;
import com.terapia.api.faturamento.dto.AtualizarLancamentoRequest;
import com.terapia.api.faturamento.dto.CriarLancamentoRequest;
import com.terapia.api.faturamento.dto.LancamentoResponse;
import com.terapia.api.faturamento.dto.PacoteResponse;
import com.terapia.api.faturamento.dto.ResumoFinanceiroResponse;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Regras financeiras:
 *
 * - Uma sessao gera no maximo um lancamento (indice unico em agendamento_id).
 * - Lancamento so existe para sessao CONCLUIDA: o que se cobra e o
 *   atendimento que aconteceu.
 * - Lancamento do tipo PACOTE consome uma sessao do pacote ativo do cliente,
 *   na mesma transacao e com lock de escrita sobre o pacote.
 * - Excluir um lancamento de pacote devolve a sessao consumida.
 */
@Service
public class LancamentoService {

    private final LancamentoRepository lancamentoRepository;
    private final PacoteRepository pacoteRepository;
    private final AgendamentoService agendamentoService;
    private final AgendamentoRepository agendamentoRepository;

    public LancamentoService(LancamentoRepository lancamentoRepository,
            PacoteRepository pacoteRepository,
            AgendamentoService agendamentoService,
            AgendamentoRepository agendamentoRepository) {
        this.lancamentoRepository = lancamentoRepository;
        this.pacoteRepository = pacoteRepository;
        this.agendamentoService = agendamentoService;
        this.agendamentoRepository = agendamentoRepository;
    }

    @Transactional(readOnly = true)
    public List<LancamentoResponse> listar(LocalDate inicio, LocalDate fim,
            StatusLancamento status, UUID clienteId) {
        if (inicio != null && fim != null && fim.isBefore(inicio)) {
            throw new OperacaoInvalidaException("A data final não pode ser anterior à data inicial.");
        }
        List<Lancamento> lancamentos = lancamentoRepository.buscar(inicio, fim, status, clienteId);
        Map<UUID, Integer> posicoes = posicoesNosPacotes(lancamentos);
        return lancamentos.stream()
                .map(l -> LancamentoResponse.from(l, posicoes.get(l.getId())))
                .toList();
    }

    @Transactional(readOnly = true)
    public LancamentoResponse buscarPorId(UUID id) {
        return comPosicao(buscarEntidade(id));
    }

    @Transactional
    public LancamentoResponse criar(CriarLancamentoRequest req) {
        Agendamento agendamento = agendamentoService.buscarEntidade(req.agendamentoId());

        if (agendamento.getStatus() != StatusAgendamento.CONCLUIDO) {
            throw new OperacaoInvalidaException(
                    "O lançamento financeiro só pode ser registrado depois que a sessão for concluída.");
        }
        if (lancamentoRepository.existsByAgendamentoId(agendamento.getId())) {
            throw new RegraDeNegocioException("Esta sessão já tem um lançamento financeiro registrado.");
        }

        Pacote pacote = null;
        if (req.tipo() == TipoLancamento.PACOTE) {
            pacote = pacoteRepository
                    .findAtivoDoClienteParaAtualizar(agendamento.getCliente().getId())
                    .orElseThrow(() -> new RegraDeNegocioException(
                            "Este cliente não tem pacote ativo. Crie o pacote ou registre a sessão como avulsa."));
            pacote.consumirSessao();
        }

        Lancamento lancamento = new Lancamento(agendamento, pacote, req.valor(),
                req.formaPagamento(), req.status(), req.tipo());
        lancamentoRepository.save(lancamento);
        // flush implicito no calculo da posicao: o proprio lancamento recem
        // criado precisa entrar na contagem da ordem dentro do pacote.
        return comPosicao(lancamento);
    }

    @Transactional
    public LancamentoResponse alterarStatus(UUID id, StatusLancamento novo) {
        Lancamento lancamento = buscarEntidade(id);
        lancamento.alterarStatus(novo);
        return comPosicao(lancamento);
    }

    /** Valor e forma de pagamento sao corrigiveis; tipo e sessao, nao. */
    @Transactional
    public LancamentoResponse atualizar(UUID id, AtualizarLancamentoRequest req) {
        Lancamento lancamento = buscarEntidade(id);
        lancamento.atualizarCobranca(req.valor(), req.formaPagamento());
        return comPosicao(lancamento);
    }

    /**
     * Excluir devolve a sessao ao pacote. O pacote so volta a ficar ativo se
     * o cliente nao tiver outro pacote ativo nesse meio tempo — dois ativos
     * ao mesmo tempo violariam o indice unico parcial.
     */
    @Transactional
    public void excluir(UUID id) {
        Lancamento lancamento = buscarEntidade(id);
        Pacote pacote = lancamento.getPacote();

        lancamentoRepository.delete(lancamento);

        if (pacote != null) {
            Pacote comLock = pacoteRepository.findById(pacote.getId()).orElse(null);
            if (comLock != null) {
                boolean podeReativar = !pacoteRepository
                        .existeOutroAtivoDoCliente(comLock.getCliente().getId(), comLock.getId());
                comLock.devolverSessao(podeReativar);
            }
        }
    }

    // -------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public ResumoFinanceiroResponse resumoMensal(YearMonth mes) {
        LocalDate inicio = mes.atDay(1);
        LocalDate fim = mes.atEndOfMonth();

        BigDecimal recebido = lancamentoRepository
                .somarPorStatusNoPeriodo(inicio, fim, StatusLancamento.PAGO);
        BigDecimal aReceber = lancamentoRepository
                .somarPorStatusNoPeriodo(inicio, fim, StatusLancamento.PENDENTE);
        long sessoesPagas = lancamentoRepository
                .contarPorStatusNoPeriodo(inicio, fim, StatusLancamento.PAGO);
        long sessoesPendentes = lancamentoRepository
                .contarPorStatusNoPeriodo(inicio, fim, StatusLancamento.PENDENTE);
        long sessoesRealizadas = agendamentoRepository
                .contarPorPeriodoEStatus(inicio, fim, StatusAgendamento.CONCLUIDO);

        List<PacoteResponse> pacotesAtivos = pacoteRepository.buscar(true).stream()
                .map(PacoteResponse::from).toList();

        return new ResumoFinanceiroResponse(mes, recebido, sessoesPagas, aReceber,
                sessoesPendentes, pacotesAtivos.size(), sessoesRealizadas, pacotesAtivos);
    }

    private Lancamento buscarEntidade(UUID id) {
        return lancamentoRepository.findByIdCompleto(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Lançamento não encontrado."));
    }

    private LancamentoResponse comPosicao(Lancamento lancamento) {
        return LancamentoResponse.from(lancamento, posicoesNosPacotes(List.of(lancamento)).get(lancamento.getId()));
    }

    /**
     * Posicao de cada lancamento dentro do seu pacote.
     *
     * Uma consulta por pacote presente no resultado — nao uma por linha.
     * Como cada cliente tem no maximo um pacote ativo, sao poucas consultas
     * mesmo listando o mes inteiro.
     */
    private Map<UUID, Integer> posicoesNosPacotes(List<Lancamento> lancamentos) {
        Set<UUID> pacotes = new HashSet<>();
        for (Lancamento l : lancamentos) {
            if (l.getPacote() != null) {
                pacotes.add(l.getPacote().getId());
            }
        }

        Map<UUID, Integer> posicoes = new HashMap<>();
        for (UUID pacoteId : pacotes) {
            List<UUID> ordenados = lancamentoRepository.idsOrdenadosDoPacote(pacoteId);
            for (int i = 0; i < ordenados.size(); i++) {
                posicoes.put(ordenados.get(i), i + 1);
            }
        }
        return posicoes;
    }
}
