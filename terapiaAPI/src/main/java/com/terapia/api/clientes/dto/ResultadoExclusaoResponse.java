package com.terapia.api.clientes.dto;

import com.terapia.api.clientes.ClienteService.ResultadoExclusao;

public record ResultadoExclusaoResponse(ResultadoExclusao resultado, String mensagem) {

    public static ResultadoExclusaoResponse de(ResultadoExclusao resultado) {
        String mensagem = resultado == ResultadoExclusao.EXCLUIDO
                ? "Cliente excluido."
                : "Cliente possui historico de atendimentos e foi inativado em vez de excluido.";
        return new ResultadoExclusaoResponse(resultado, mensagem);
    }
}
