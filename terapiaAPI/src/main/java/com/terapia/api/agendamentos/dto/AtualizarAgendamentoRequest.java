package com.terapia.api.agendamentos.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

public record AtualizarAgendamentoRequest(
        @NotNull(message = "Cliente é obrigatório.") UUID clienteId,
        @NotNull(message = "Data é obrigatória.") LocalDate data,
        @NotNull(message = "Hora é obrigatória.") LocalTime hora,
        @NotNull(message = "Duração é obrigatória.")
        @Positive(message = "Duração deve ser maior que zero.")
        @Max(value = 480, message = "A duração máxima de uma sessão é de 480 minutos.") Integer duracao,
        @NotBlank(message = "Tipo de terapia é obrigatório.")
        @Size(max = 100, message = "Tipo de terapia deve ter no máximo 100 caracteres.") String tipoTerapia
) {}
