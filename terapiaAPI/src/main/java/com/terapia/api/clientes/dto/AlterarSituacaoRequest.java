package com.terapia.api.clientes.dto;

import jakarta.validation.constraints.NotNull;

public record AlterarSituacaoRequest(
        @NotNull(message = "Situação (ativo) é obrigatória.") Boolean ativo
) {}
