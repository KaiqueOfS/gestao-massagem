package com.terapia.api.prontuarios.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record CriarProntuarioRequest(
        @NotNull(message = "Agendamento é obrigatório.") UUID agendamentoId,
        @NotNull(message = "Dados do prontuário são obrigatórios.") @Valid SalvarProntuarioRequest dados
) {}
