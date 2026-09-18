package com.terapia.api.clientes.dto;

import jakarta.validation.constraints.NotNull;

public record AlterarSituacaoRequest(
        @NotNull(message = "Situacao (ativo) e obrigatoria.") Boolean ativo
) {}
