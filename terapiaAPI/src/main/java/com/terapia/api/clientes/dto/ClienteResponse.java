package com.terapia.api.clientes.dto;

import com.terapia.api.clientes.Cliente;
import com.terapia.api.clientes.Sexo;
import com.terapia.api.clientes.TipoAtendimento;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

public record ClienteResponse(
        UUID id,
        String nome,
        LocalDate dataNascimento,
        String telefone,
        String email,
        Sexo sexo,
        String profissao,
        String queixaPrincipal,
        String condicoesSaude,
        String medicamentos,
        String observacoes,
        TipoAtendimento tipoAtendimento,
        boolean ativo,
        LocalDateTime createdAt,
        /** Versao atual do registro. Quem for editar precisa devolver este valor. */
        Long versao
) {
    public static ClienteResponse from(Cliente c) {
        return new ClienteResponse(
                c.getId(), c.getNome(), c.getDataNascimento(), c.getTelefone(),
                c.getEmail(), c.getSexo(), c.getProfissao(), c.getQueixaPrincipal(),
                c.getCondicoesSaude(), c.getMedicamentos(), c.getObservacoes(),
                c.getTipoAtendimento(), c.isAtivo(), c.getCreatedAt(), c.getVersao()
        );
    }
}
