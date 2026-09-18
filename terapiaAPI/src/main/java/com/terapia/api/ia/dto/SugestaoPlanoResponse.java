package com.terapia.api.ia.dto;

import java.time.Instant;
import java.util.List;

/**
 * Sugestao de plano terapeutico, estruturada.
 *
 * Estruturada, e nao um bloco de texto, por um motivo de produto: a terapeuta
 * precisa poder aproveitar uma parte e descartar outra. Com texto corrido, a
 * escolha seria "aceito tudo ou reescrevo tudo"; separada em frequencia,
 * terapia e metas, cada pedaco entra no plano por decisao dela.
 *
 * Nada aqui e gravado pelo backend. A resposta existe para ser exibida,
 * editada e — se a terapeuta quiser — aproveitada no formulario do plano.
 */
public record SugestaoPlanoResponse(
        /** Frequencia de acompanhamento sugerida. Ex.: "1 a 2 sessoes por semana". */
        String frequencia,

        TerapiaSugerida terapia,

        /** Metas propostas, cada uma editavel e descartavel em separado. */
        List<String> metas,

        String modelo,
        Instant geradoEm,
        String aviso
) {
    private static final String AVISO =
            "Sugestao gerada por IA a partir das informacoes que voce enviou. "
            + "Nao e diagnostico nem conduta definida: revise, edite e decida antes de aplicar.";

    /**
     * A parte mais detalhada da sugestao.
     *
     * A justificativa e os pontos de atencao existem para que a terapeuta
     * entenda POR QUE a sugestao apareceu — e possa discordar com base em
     * algo concreto, em vez de receber uma recomendacao fechada.
     */
    public record TerapiaSugerida(
            String modalidade,
            String objetivo,
            List<String> tecnicas,
            List<String> regioes,
            String duracaoSugerida,
            String justificativa,
            List<String> pontosDeAtencao,
            List<String> alternativas
    ) {}

    public static SugestaoPlanoResponse de(String frequencia, TerapiaSugerida terapia,
            List<String> metas, String modelo) {
        return new SugestaoPlanoResponse(frequencia, terapia, metas, modelo, Instant.now(), AVISO);
    }
}
