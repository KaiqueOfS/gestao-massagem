package com.terapia.api.prontuarios.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record CriarProntuarioRequest(
        @NotNull(message = "Agendamento e obrigatorio.") UUID agendamentoId,
        @NotNull(message = "Dados do prontuario sao obrigatorios.") @Valid SalvarProntuarioRequest dados
) {}
