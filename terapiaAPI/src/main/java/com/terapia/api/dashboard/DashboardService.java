package com.terapia.api.dashboard;

import com.terapia.api.agendamentos.AgendamentoRepository;
import com.terapia.api.agendamentos.StatusAgendamento;
import com.terapia.api.agendamentos.dto.AgendamentoResponse;
import com.terapia.api.clientes.ClienteRepository;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DashboardService {

    private static final int MAX_PROXIMOS = 5;
    private static final int MAX_PENDENTES = 5;

    private final AgendamentoRepository agendamentoRepository;
    private final ClienteRepository clienteRepository;

    public DashboardService(AgendamentoRepository agendamentoRepository,
            ClienteRepository clienteRepository) {
        this.agendamentoRepository = agendamentoRepository;
        this.clienteRepository = clienteRepository;
    }

    @Transactional(readOnly = true)
    public DashboardResponse montar() {
        LocalDate hoje = LocalDate.now();
        LocalDate inicioSemana = hoje.with(DayOfWeek.MONDAY);
        LocalDate fimSemana = inicioSemana.plusDays(6);

        List<AgendamentoResponse> sessoesDeHoje = agendamentoRepository
                .buscar(hoje, hoje, null, null).stream()
                .map(AgendamentoResponse::from).toList();

        // Proximos atendimentos a partir de amanha: o que e de hoje ja esta
        // na lista acima, e repetir seria ruido.
        List<AgendamentoResponse> proximos = agendamentoRepository
                .findProximos(hoje.plusDays(1), PageRequest.of(0, MAX_PROXIMOS)).stream()
                .map(AgendamentoResponse::from).toList();

        return new DashboardResponse(
                hoje,
                sessoesDeHoje,
                proximos,
                clienteRepository.countByAtivoTrue(),
                agendamentoRepository.contarPorPeriodoEStatus(inicioSemana, fimSemana,
                        StatusAgendamento.CONCLUIDO),
                agendamentoRepository.contarPorPeriodoEStatus(inicioSemana, fimSemana,
                        StatusAgendamento.AGENDADO),
                agendamentoRepository.contarConcluidosSemProntuario(),
                agendamentoRepository.findConcluidosSemProntuario(PageRequest.of(0, MAX_PENDENTES)).stream()
                        .map(AgendamentoResponse::from).toList());
    }
}
