package com.terapia.api.prontuarios;

import com.terapia.api.agendamentos.Agendamento;
import com.terapia.api.agendamentos.AgendamentoService;
import com.terapia.api.agendamentos.StatusAgendamento;
import com.terapia.api.common.exception.OperacaoInvalidaException;
import com.terapia.api.common.exception.RecursoNaoEncontradoException;
import com.terapia.api.common.exception.RegraDeNegocioException;
import com.terapia.api.prontuarios.dto.CriarProntuarioRequest;
import com.terapia.api.prontuarios.dto.ProntuarioResponse;
import com.terapia.api.prontuarios.dto.SalvarProntuarioRequest;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Area sensivel: nada aqui escreve conteudo clinico em log, mensagem de erro
 * ou query string. As mensagens de erro citam apenas o recurso, nunca o texto
 * registrado pela terapeuta.
 */
@Service
public class ProntuarioService {

    private final ProntuarioRepository prontuarioRepository;
    private final AgendamentoService agendamentoService;

    public ProntuarioService(ProntuarioRepository prontuarioRepository,
            AgendamentoService agendamentoService) {
        this.prontuarioRepository = prontuarioRepository;
        this.agendamentoService = agendamentoService;
    }

    @Transactional(readOnly = true)
    public ProntuarioResponse buscarPorId(UUID id) {
        return ProntuarioResponse.from(buscarEntidade(id));
    }

    @Transactional(readOnly = true)
    public ProntuarioResponse buscarPorAgendamento(UUID agendamentoId) {
        return prontuarioRepository.findByAgendamentoId(agendamentoId)
                .map(ProntuarioResponse::from)
                .orElseThrow(() -> new RecursoNaoEncontradoException(
                        "Nenhum prontuário registrado para esta sessão."));
    }

    @Transactional(readOnly = true)
    public List<ProntuarioResponse> historicoDoCliente(UUID clienteId) {
        return prontuarioRepository.findHistoricoDoCliente(clienteId).stream()
                .map(ProntuarioResponse::from).toList();
    }

    /**
     * So existe prontuario de sessao que aconteceu. Concluir o agendamento e
     * o ato que declara isso, entao e a pre-condicao para o registro clinico.
     */
    @Transactional
    public ProntuarioResponse criar(CriarProntuarioRequest req) {
        Agendamento agendamento = agendamentoService.buscarEntidade(req.agendamentoId());

        if (agendamento.getStatus() != StatusAgendamento.CONCLUIDO) {
            throw new OperacaoInvalidaException(
                    "O prontuário só pode ser registrado depois que a sessão for concluída.");
        }
        if (prontuarioRepository.existsByAgendamentoId(agendamento.getId())) {
            throw new RegraDeNegocioException("Esta sessão já possui um prontuário registrado.");
        }

        Prontuario prontuario = new Prontuario(agendamento);
        aplicar(prontuario, req.dados(), agendamento);
        return ProntuarioResponse.from(prontuarioRepository.save(prontuario));
    }

    @Transactional
    public ProntuarioResponse atualizar(UUID id, SalvarProntuarioRequest dados) {
        Prontuario prontuario = buscarEntidade(id);
        aplicar(prontuario, dados, prontuario.getAgendamento());
        return ProntuarioResponse.from(prontuario);
    }

    @Transactional
    public void excluir(UUID id) {
        Prontuario prontuario = prontuarioRepository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Prontuário não encontrado."));
        prontuarioRepository.delete(prontuario);
    }

    // -------------------------------------------------------------------------

    private Prontuario buscarEntidade(UUID id) {
        return prontuarioRepository.findByIdCompleto(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Prontuário não encontrado."));
    }

    private void aplicar(Prontuario prontuario, SalvarProntuarioRequest d, Agendamento agendamento) {
        // Sem duracao informada, vale a duracao planejada do agendamento.
        Integer duracao = d.duracao() != null ? d.duracao() : agendamento.getDuracao();
        prontuario.preencher(
                limpar(d.queixaPaciente()), limpar(d.terapiaRealizada()), limpar(d.tecnicasUtilizadas()),
                limpar(d.musculosTrabalhados()), limpar(d.materiaisUtilizados()), limpar(d.feedbackPre()),
                limpar(d.feedbackPos()), limpar(d.relatoTerapeuta()), limpar(d.observacoesProximaSessao()),
                duracao);
    }

    private String limpar(String valor) {
        if (valor == null) {
            return null;
        }
        String t = valor.trim();
        return t.isEmpty() ? null : t;
    }
}
