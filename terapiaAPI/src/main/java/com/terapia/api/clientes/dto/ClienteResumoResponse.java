package com.terapia.api.clientes.dto;

import com.terapia.api.clientes.Cliente;
import com.terapia.api.clientes.TipoAtendimento;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Cliente na listagem.
 *
 * Deliberadamente sem queixa principal, condicoes de saude, medicamentos e
 * observacoes: a tela de lista mostra nome, contato, modalidade e situacao, e
 * nada mais. Mandar a ficha clinica inteira de todos os clientes numa unica
 * resposta seria expor dado sensivel sem necessidade — esses campos vem no
 * GET /api/clientes/{id}, quando a terapeuta abre a ficha de fato.
 */
public record ClienteResumoResponse(
        UUID id,
        String nome,
        String telefone,
        TipoAtendimento tipoAtendimento,
        boolean ativo,
        LocalDateTime createdAt
) {
    public static ClienteResumoResponse from(Cliente c) {
        return new ClienteResumoResponse(
                c.getId(), c.getNome(), c.getTelefone(),
                c.getTipoAtendimento(), c.isAtivo(), c.getCreatedAt());
    }
}
