package com.terapia.api.faturamento.dto;

import com.terapia.api.faturamento.Pacote;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

public record PacoteResponse(
        UUID id,
        UUID clienteId,
        String nomeCliente,
        Integer totalSessoes,
        Integer sessoesRealizadas,
        Integer sessoesRestantes,
        BigDecimal valorTotal,
        String descricao,
        boolean ativo,
        LocalDateTime createdAt
) {
    public static PacoteResponse from(Pacote p) {
        return new PacoteResponse(
                p.getId(), p.getCliente().getId(), p.getCliente().getNome(),
                p.getTotalSessoes(), p.getSessoesRealizadas(),
                p.getTotalSessoes() - p.getSessoesRealizadas(),
                p.getValorTotal(), p.getDescricao(), p.isAtivo(), p.getCreatedAt());
    }
}
