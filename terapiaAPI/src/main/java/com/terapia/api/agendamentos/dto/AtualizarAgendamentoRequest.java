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
        @NotNull(message = "Cliente e obrigatorio.") UUID clienteId,
        @NotNull(message = "Data e obrigatoria.") LocalDate data,
        @NotNull(message = "Hora e obrigatoria.") LocalTime hora,
        @NotNull(message = "Duracao e obrigatoria.")
        @Positive(message = "Duracao deve ser maior que zero.")
        @Max(value = 480, message = "Duracao maxima de uma sessao e 480 minutos.") Integer duracao,
        @NotBlank(message = "Tipo de terapia e obrigatorio.")
        @Size(max = 100, message = "Tipo de terapia deve ter no maximo 100 caracteres.") String tipoTerapia
) {}
