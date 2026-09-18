package com.terapia.api.agendamentos.dto;

import com.terapia.api.agendamentos.StatusAgendamento;
import jakarta.validation.constraints.NotNull;

public record AlterarStatusRequest(
        @NotNull(message = "Status e obrigatorio.") StatusAgendamento status
) {}
