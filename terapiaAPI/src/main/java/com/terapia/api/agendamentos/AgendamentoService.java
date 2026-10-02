package com.terapia.api.agendamentos;

import com.terapia.api.agendamentos.dto.AgendamentoResponse;
import com.terapia.api.agendamentos.dto.AlterarStatusRequest;
import com.terapia.api.agendamentos.dto.AtualizarAgendamentoRequest;
import com.terapia.api.agendamentos.dto.CriarAgendamentoRequest;
import com.terapia.api.clientes.Cliente;
import com.terapia.api.clientes.ClienteRepository;
import com.terapia.api.common.exception.OperacaoInvalidaException;
import com.terapia.api.common.exception.RecursoNaoEncontradoException;
import com.terapia.api.common.exception.RegraDeNegocioException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AgendamentoService {

    private static final int MINUTOS_EM_UM_DIA = 24 * 60;

    // Limites de sanidade, nao de negocio: pegam o ano digitado errado (2062,
    // 1926) sem impedir o registro de uma sessao que realmente aconteceu.
    private static final LocalDate DATA_MINIMA = LocalDate.of(2000, 1, 1);
    private static final int ANOS_A_FRENTE = 5;

    private final AgendamentoRepository agendamentoRepository;
    private final ClienteRepository clienteRepository;

    public AgendamentoService(AgendamentoRepository agendamentoRepository,
            ClienteRepository clienteRepository) {
        this.agendamentoRepository = agendamentoRepository;
        this.clienteRepository = clienteRepository;
    }

    /**
     * Um unico endpoint de listagem cobre as duas vistas da proposta: a vista
     * diaria passa inicio = fim = o dia; a vista mensal passa o primeiro e o
     * ultimo dia do mes.
     */
    @Transactional(readOnly = true)
    public List<AgendamentoResponse> listar(LocalDate inicio, LocalDate fim,
            StatusAgendamento status, UUID clienteId) {
        if (inicio != null && fim != null && fim.isBefore(inicio)) {
            throw new OperacaoInvalidaException("A data final não pode ser anterior à data inicial.");
        }
        return agendamentoRepository.buscar(inicio, fim, status, clienteId).stream()
                .map(AgendamentoResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public AgendamentoResponse buscarPorId(UUID id) {
        return AgendamentoResponse.from(buscarEntidade(id));
    }

    @Transactional(readOnly = true)
    public Agendamento buscarEntidade(UUID id) {
        return agendamentoRepository.findByIdComCliente(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Agendamento não encontrado."));
    }

    @Transactional
    public AgendamentoResponse criar(CriarAgendamentoRequest req) {
        validarDataRazoavel(req.data());
        agendamentoRepository.travarAgenda();
        validarSemSobreposicao(req.data(), req.hora(), req.duracao(), null);

        Cliente cliente = clienteRepository.findById(req.clienteId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Cliente não encontrado."));

        if (!cliente.isAtivo()) {
            throw new OperacaoInvalidaException(
                    "Não é possível agendar para um cliente inativo. Reative o cadastro primeiro.");
        }

        // Um agendamento sempre nasce AGENDADO: concluir ou cancelar e uma
        // transicao explicita, nao um estado inicial escolhido pelo cliente HTTP.
        Agendamento agendamento = new Agendamento(cliente, req.data(), req.hora(),
                req.duracao(), req.tipoTerapia().trim(), StatusAgendamento.AGENDADO);
        return AgendamentoResponse.from(agendamentoRepository.save(agendamento));
    }

    @Transactional
    public AgendamentoResponse atualizar(UUID id, AtualizarAgendamentoRequest req) {
        Agendamento agendamento = buscarEntidade(id);

        if (agendamento.getStatus() != StatusAgendamento.AGENDADO) {
            throw new OperacaoInvalidaException(
                    "Somente agendamentos com status AGENDADO podem ser editados.");
        }

        validarDataRazoavel(req.data());
        agendamentoRepository.travarAgenda();
        validarSemSobreposicao(req.data(), req.hora(), req.duracao(), id);

        Cliente cliente = clienteRepository.findById(req.clienteId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Cliente não encontrado."));

        agendamento.atualizar(cliente, req.data(), req.hora(), req.duracao(), req.tipoTerapia().trim());
        return AgendamentoResponse.from(agendamento);
    }

    @Transactional
    public AgendamentoResponse alterarStatus(UUID id, AlterarStatusRequest req) {
        Agendamento agendamento = buscarEntidade(id);

        StatusAgendamento atual = agendamento.getStatus();
        StatusAgendamento novo = req.status();

        if (atual == novo) {
            return AgendamentoResponse.from(agendamento);
        }

        boolean transicaoValida = atual == StatusAgendamento.AGENDADO
                && (novo == StatusAgendamento.CONCLUIDO || novo == StatusAgendamento.CANCELADO);

        if (!transicaoValida) {
            throw new OperacaoInvalidaException(
                    "Uma sessão " + rotulo(atual) + " não pode ser alterada para " + rotulo(novo) + ".");
        }

        if (novo == StatusAgendamento.CONCLUIDO) {
            validarJaComecou(agendamento);
            agendamento.concluir();
        } else {
            agendamento.cancelar();
        }

        return AgendamentoResponse.from(agendamento);
    }

    @Transactional
    public void excluir(UUID id) {
        Agendamento agendamento = buscarEntidade(id);

        if (agendamento.getStatus() != StatusAgendamento.AGENDADO) {
            throw new OperacaoInvalidaException(
                    "Somente sessões ainda agendadas podem ser excluídas. Uma sessão concluída ou "
                    + "cancelada faz parte do histórico do cliente.");
        }

        agendamentoRepository.delete(agendamento);
    }

    // -------------------------------------------------------------------------

    /**
     * Conflito de agenda e sobreposicao de intervalos, nao coincidencia de
     * horario inicial: uma sessao de 1h30 as 09:00 ocupa ate 10:30 e impede
     * uma nova as 10:00. Sessoes canceladas liberam o horario.
     */
    private void validarSemSobreposicao(LocalDate data, LocalTime hora, Integer duracao, UUID ignorarId) {
        // Minutos desde a meia-noite, e nao LocalTime: uma sessao das 23:00
        // com 60 minutos termina em 00:00, que LocalTime nao considera
        // posterior a 23:00 — a comparacao direta rejeitaria uma sessao
        // perfeitamente valida que termina exatamente a meia-noite.
        int inicioNovo = minutosDoDia(hora);
        int fimNovo = inicioNovo + duracao;

        if (fimNovo > MINUTOS_EM_UM_DIA) {
            throw new OperacaoInvalidaException(
                    "A sessão ultrapassa a meia-noite. Reduza a duração ou escolha outro horário.");
        }

        for (Agendamento existente : agendamentoRepository.findOcupandoHorarioNaData(data)) {
            if (ignorarId != null && existente.getId().equals(ignorarId)) {
                continue;
            }
            int inicioExistente = minutosDoDia(existente.getHora());
            int fimExistente = inicioExistente + existente.getDuracao();

            if (inicioNovo < fimExistente && inicioExistente < fimNovo) {
                throw new RegraDeNegocioException(
                        "Conflito de horário: já existe uma sessão das " + formatarMinutos(inicioExistente)
                        + " às " + formatarMinutos(fimExistente) + " neste dia.");
            }
        }
    }

    private int minutosDoDia(LocalTime hora) {
        return hora.getHour() * 60 + hora.getMinute();
    }

    private String formatarMinutos(int minutos) {
        return String.format("%02d:%02d", (minutos / 60) % 24, minutos % 60);
    }

    /**
     * Sessao que ja aconteceu pode ser registrada: o prontuario e o registro
     * clinico do que de fato ocorreu, e a data dele tem de ser a real. Recusar
     * o passado empurrava a terapeuta a agendar para o futuro so para poder
     * concluir — e o prontuario nascia com a data errada. O que protege contra
     * erro de digitacao e o intervalo de sanidade abaixo, nao o relogio.
     */
    private void validarDataRazoavel(LocalDate data) {
        if (data.isBefore(DATA_MINIMA) || data.isAfter(LocalDate.now().plusYears(ANOS_A_FRENTE))) {
            throw new OperacaoInvalidaException(
                    "Data fora do intervalo aceito (de 2000 até " + ANOS_A_FRENTE
                    + " anos à frente). Confira o ano.");
        }
    }

    /**
     * Concluir e declarar que a sessao aconteceu; antes do horario de inicio
     * isso ainda nao e verdade. O momento de comparacao e o "agora" de Sao
     * Paulo (ver TerapiaApiApplication).
     */
    private void validarJaComecou(Agendamento agendamento) {
        LocalDateTime inicio = agendamento.getData().atTime(agendamento.getHora());
        if (inicio.isAfter(LocalDateTime.now())) {
            throw new OperacaoInvalidaException(
                    "Esta sessão ainda não começou (" + formatarDataHora(inicio)
                    + "). Só é possível concluí-la a partir do horário de início.");
        }
    }

    private String formatarDataHora(LocalDateTime dataHora) {
        return DateTimeFormatter.ofPattern("dd/MM/yyyy 'às' HH:mm").format(dataHora);
    }

    private String rotulo(StatusAgendamento status) {
        return switch (status) {
            case AGENDADO -> "agendada";
            case CONCLUIDO -> "concluída";
            case CANCELADO -> "cancelada";
        };
    }
}
