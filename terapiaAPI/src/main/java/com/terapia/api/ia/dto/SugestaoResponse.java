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
            "Sugestão gerada por IA a partir das informações enviadas. "
            + "Revise e edite antes de salvar: a decisão clínica é sua.";

    public static SugestaoResponse de(String sugestao, String modelo) {
        return new SugestaoResponse(sugestao, modelo, Instant.now(), AVISO);
    }
}
