package com.terapia.api.ia;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Contrato de saida da sugestao de plano, em JSON Schema.
 *
 * Os campos aqui NAO sao uma invencao deste arquivo: sao exatamente os que o
 * LeitorDeSugestaoDePlano le. O parser continua sendo a autoridade — este
 * esquema existe para que o provedor que saiba impor formato (o Groq impoe
 * por constrained decoding) entregue de primeira o que o parser ja esperava,
 * em vez de o parser ter que tolerar desvio.
 *
 * Se um campo mudar no parser ou no DTO, muda aqui. Nao o contrario.
 *
 * Fica fora do provider de proposito: formato de saida e contrato da
 * aplicacao, nao detalhe de transporte de um fornecedor.
 */
final class EsquemaDoPlano {

    private EsquemaDoPlano() {}

    /**
     * strict=true na Groq exige que TODO campo esteja em "required" e que
     * objetos tragam additionalProperties=false. Campo sem conteudo vem como
     * string vazia ou lista vazia — o parser ja trata os dois como ausencia,
     * entao "obrigatorio no esquema" nao vira texto inventado na tela.
     */
    static Map<String, Object> json() {
        Map<String, Object> terapia = objeto(
                Map.of(
                        "modalidade", texto(),
                        "objetivo", texto(),
                        "tecnicas", listaDeTexto(),
                        "regioes", listaDeTexto(),
                        "duracaoSugerida", texto(),
                        "justificativa", texto(),
                        "pontosDeAtencao", listaDeTexto(),
                        "alternativas", listaDeTexto()),
                List.of("modalidade", "objetivo", "tecnicas", "regioes",
                        "duracaoSugerida", "justificativa", "pontosDeAtencao", "alternativas"));

        Map<String, Object> propriedades = new LinkedHashMap<>();
        propriedades.put("frequencia", texto());
        propriedades.put("terapia", terapia);
        propriedades.put("metas", listaDeTexto());

        return objeto(propriedades, List.of("frequencia", "terapia", "metas"));
    }

    private static Map<String, Object> objeto(Map<String, Object> propriedades, List<String> obrigatorios) {
        Map<String, Object> no = new LinkedHashMap<>();
        no.put("type", "object");
        no.put("properties", propriedades);
        no.put("required", obrigatorios);
        no.put("additionalProperties", false);
        return no;
    }

    private static Map<String, Object> texto() {
        return Map.of("type", "string");
    }

    private static Map<String, Object> listaDeTexto() {
        return Map.of("type", "array", "items", Map.of("type", "string"));
    }
}
