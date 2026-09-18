package com.terapia.api.faturamento.dto;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

/**
 * Os quatro numeros do topo da tela de faturamento, mais os pacotes em
 * andamento. Tudo calculado no banco: o frontend nao soma dinheiro.
 */
public record ResumoFinanceiroResponse(
        YearMonth mes,
        BigDecimal recebido,
        long sessoesPagas,
        BigDecimal aReceber,
        long sessoesPendentes,
        long pacotesAtivos,
        long sessoesRealizadas,
        List<PacoteResponse> pacotesEmAndamento
) {}
