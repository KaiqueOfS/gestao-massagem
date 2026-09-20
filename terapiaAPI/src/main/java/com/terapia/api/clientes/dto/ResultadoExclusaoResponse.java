package com.terapia.api.clientes.dto;

import com.terapia.api.clientes.ClienteService.ResultadoExclusao;

public record ResultadoExclusaoResponse(ResultadoExclusao resultado, String mensagem) {

    public static ResultadoExclusaoResponse de(ResultadoExclusao resultado) {
        String mensagem = resultado == ResultadoExclusao.EXCLUIDO
                ? "Cliente excluído."
                : "Cliente possui histórico de atendimentos e foi inativado em vez de excluído.";
        return new ResultadoExclusaoResponse(resultado, mensagem);
    }
}
