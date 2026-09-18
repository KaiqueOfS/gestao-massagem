package com.terapia.api.prontuarios.dto;

import com.terapia.api.agendamentos.Agendamento;
import com.terapia.api.prontuarios.Prontuario;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.UUID;

public record ProntuarioResponse(
        UUID id,
        UUID agendamentoId,
        UUID clienteId,
        String nomeCliente,
        LocalDate dataSessao,
        LocalTime horaSessao,
        String tipoTerapia,
        String queixaPaciente,
        String terapiaRealizada,
        String tecnicasUtilizadas,
        String musculosTrabalhados,
        String materiaisUtilizados,
        String feedbackPre,
        String feedbackPos,
        String relatoTerapeuta,
        String observacoesProximaSessao,
        Integer duracao,
        LocalDateTime createdAt
) {
    public static ProntuarioResponse from(Prontuario p) {
        Agendamento a = p.getAgendamento();
        return new ProntuarioResponse(
                p.getId(), a.getId(), a.getCliente().getId(), a.getCliente().getNome(),
                a.getData(), a.getHora(), a.getTipoTerapia(),
                p.getQueixaPaciente(), p.getTerapiaRealizada(), p.getTecnicasUtilizadas(),
                p.getMusculosTrabalhados(), p.getMateriaisUtilizados(), p.getFeedbackPre(),
                p.getFeedbackPos(), p.getRelatoTerapeuta(), p.getObservacoesProximaSessao(),
                p.getDuracao(), p.getCreatedAt());
    }
}
