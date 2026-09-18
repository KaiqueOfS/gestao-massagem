package com.terapia.api.agendamentos.dto;

import com.terapia.api.agendamentos.Agendamento;
import com.terapia.api.agendamentos.StatusAgendamento;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.UUID;

public record AgendamentoResponse(
        UUID id,
        UUID clienteId,
        String nomeCliente,
        LocalDate data,
        LocalTime hora,
        Integer duracao,
        String tipoTerapia,
        StatusAgendamento status,
        LocalDateTime concluidoEm,
        LocalDateTime canceladoEm,
        LocalDateTime createdAt
) {
    public static AgendamentoResponse from(Agendamento a) {
        return new AgendamentoResponse(
                a.getId(),
                a.getCliente().getId(),
                a.getCliente().getNome(),
                a.getData(),
                a.getHora(),
                a.getDuracao(),
                a.getTipoTerapia(),
                a.getStatus(),
                a.getConcluidoEm(),
                a.getCanceladoEm(),
                a.getCreatedAt()
        );
    }
}
