package com.terapia.api.faturamento.dto;

import com.terapia.api.faturamento.FormaPagamento;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record AtualizarLancamentoRequest(
        @NotNull(message = "Valor é obrigatório.")
        @DecimalMin(value = "0.00", message = "Valor não pode ser negativo.")
        @Digits(integer = 8, fraction = 2, message = "Valor inválido.") BigDecimal valor,
        @NotNull(message = "Forma de pagamento é obrigatória.") FormaPagamento formaPagamento
) {}
