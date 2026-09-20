package com.terapia.api.faturamento.dto;

import com.terapia.api.faturamento.StatusLancamento;
import jakarta.validation.constraints.NotNull;

public record AlterarStatusLancamentoRequest(
        @NotNull(message = "Status é obrigatório.") StatusLancamento status
) {}
