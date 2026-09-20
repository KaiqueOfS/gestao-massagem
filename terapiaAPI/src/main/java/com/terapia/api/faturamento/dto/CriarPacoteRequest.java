package com.terapia.api.faturamento.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.UUID;

public record CriarPacoteRequest(
        @NotNull(message = "Cliente é obrigatório.") UUID clienteId,
        @NotNull(message = "Total de sessões é obrigatório.")
        @Positive(message = "Total de sessões deve ser maior que zero.")
        @Max(value = 200, message = "Total de sessões acima do razoável (máximo 200).") Integer totalSessoes,
        @NotNull(message = "Valor total é obrigatório.")
        @DecimalMin(value = "0.00", message = "Valor total não pode ser negativo.")
        @Digits(integer = 8, fraction = 2, message = "Valor total inválido.") BigDecimal valorTotal,
        @Size(max = 255, message = "Descrição é longa demais.") String descricao
) {}
