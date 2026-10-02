package com.terapia.api.faturamento.dto;

import com.terapia.api.faturamento.FormaPagamento;
import com.terapia.api.faturamento.Lancamento;
import com.terapia.api.faturamento.Pacote;
import com.terapia.api.faturamento.StatusLancamento;
import com.terapia.api.faturamento.TipoLancamento;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record LancamentoResponse(
        UUID id,
        UUID agendamentoId,
        UUID clienteId,
        String nomeCliente,
        String tipoTerapia,
        UUID pacoteId,
        /**
         * Posicao desta sessao dentro do pacote, no formato "3/24". Nulo se
         * avulso. A posicao e a ordem cronologica do lancamento dentro do
         * pacote — nao o total consumido no momento da consulta, que faria
         * todas as linhas do mesmo pacote exibirem o mesmo numero.
         */
        String posicaoNoPacote,
        BigDecimal valor,
        FormaPagamento formaPagamento,
        StatusLancamento status,
        TipoLancamento tipo,
        LocalDate data,
        /** Quando foi marcado como pago; nulo se pendente ou pago antes deste registro existir. */
        LocalDate pagoEm
) {
    public static LancamentoResponse from(Lancamento l, Integer posicao) {
        Pacote pacote = l.getPacote();
        return new LancamentoResponse(
                l.getId(), l.getAgendamento().getId(), l.getCliente().getId(),
                l.getCliente().getNome(), l.getAgendamento().getTipoTerapia(),
                pacote != null ? pacote.getId() : null,
                pacote != null && posicao != null ? posicao + "/" + pacote.getTotalSessoes() : null,
                l.getValor(), l.getFormaPagamento(), l.getStatus(), l.getTipo(), l.getData(), l.getPagoEm());
    }
}
