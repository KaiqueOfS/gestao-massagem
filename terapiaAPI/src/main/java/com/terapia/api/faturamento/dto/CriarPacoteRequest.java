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
        @NotNull(message = "Cliente e obrigatorio.") UUID clienteId,
        @NotNull(message = "Total de sessoes e obrigatorio.")
        @Positive(message = "Total de sessoes deve ser maior que zero.")
        @Max(value = 200, message = "Total de sessoes acima do razoavel (maximo 200).") Integer totalSessoes,
        @NotNull(message = "Valor total e obrigatorio.")
        @DecimalMin(value = "0.00", message = "Valor total nao pode ser negativo.")
        @Digits(integer = 8, fraction = 2, message = "Valor total invalido.") BigDecimal valorTotal,
        @Size(max = 255, message = "Descricao e longa demais.") String descricao
) {}
