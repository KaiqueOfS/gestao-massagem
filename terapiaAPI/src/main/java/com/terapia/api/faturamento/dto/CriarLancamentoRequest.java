package com.terapia.api.faturamento.dto;

import com.terapia.api.faturamento.FormaPagamento;
import com.terapia.api.faturamento.StatusLancamento;
import com.terapia.api.faturamento.TipoLancamento;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.UUID;

/**
 * O cliente do lancamento nao e informado: vem do agendamento. Assim nao ha
 * como registrar uma cobranca no nome de um cliente diferente do atendido.
 */
public record CriarLancamentoRequest(
        @NotNull(message = "Sessão é obrigatória.") UUID agendamentoId,
        @NotNull(message = "Valor é obrigatório.")
        @DecimalMin(value = "0.00", message = "Valor não pode ser negativo.")
        @Digits(integer = 8, fraction = 2, message = "Valor inválido.") BigDecimal valor,
        @NotNull(message = "Forma de pagamento é obrigatória.") FormaPagamento formaPagamento,
        @NotNull(message = "Tipo (avulso ou pacote) é obrigatório.") TipoLancamento tipo,
        StatusLancamento status
) {}
