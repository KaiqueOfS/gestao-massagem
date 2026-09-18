package com.terapia.api.ia.dto;

import java.time.Instant;

/**
 * O contrato deixa explicito o que isto e. 'sugestao' nunca e gravada por
 * conta propria: a interface mostra o texto, a terapeuta edita e so entao
 * salva no prontuario ou no plano.
 */
public record SugestaoResponse(
        String sugestao,
        String modelo,
        Instant geradoEm,
        String aviso
) {
    private static final String AVISO =
            "Sugestao gerada por IA a partir das informacoes enviadas. "
            + "Revise e edite antes de salvar: a decisao clinica e sua.";

    public static SugestaoResponse de(String sugestao, String modelo) {
        return new SugestaoResponse(sugestao, modelo, Instant.now(), AVISO);
    }
}
