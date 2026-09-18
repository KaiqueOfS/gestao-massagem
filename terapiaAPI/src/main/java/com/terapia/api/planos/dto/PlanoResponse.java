package com.terapia.api.planos.dto;

import com.terapia.api.planos.OrigemPlano;
import com.terapia.api.planos.PlanoTerapeutico;
import java.time.LocalDateTime;
import java.util.UUID;

public record PlanoResponse(
        UUID id,
        UUID clienteId,
        String nomeCliente,
        String queixaPrincipal,
        Integer nivelDor,
        String frequenciaRecomendada,
        String terapiaIndicada,
        String metas,
        String planoTexto,
        OrigemPlano origem,
        LocalDateTime createdAt
) {
    public static PlanoResponse from(PlanoTerapeutico p) {
        return new PlanoResponse(
                p.getId(), p.getCliente().getId(), p.getCliente().getNome(),
                p.getQueixaPrincipal(), p.getNivelDor(), p.getFrequenciaRecomendada(),
                p.getTerapiaIndicada(), p.getMetas(), p.getPlanoTexto(),
                p.getOrigem(), p.getCreatedAt());
    }
}
