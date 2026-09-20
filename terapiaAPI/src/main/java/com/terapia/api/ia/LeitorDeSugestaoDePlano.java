package com.terapia.api.ia;

import com.terapia.api.ia.dto.SugestaoPlanoResponse;
import com.terapia.api.ia.dto.SugestaoPlanoResponse.TerapiaSugerida;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Converte a resposta da IA em sugestao estruturada.
 *
 * O modelo devolve JSON porque a terapeuta precisa aproveitar partes da
 * sugestao em separado. Modelo de linguagem, porem, nao e um contrato: ele
 * pode envolver o JSON em cercas de markdown, escrever uma frase antes, ou
 * omitir um campo. A leitura aqui e deliberadamente tolerante quanto a forma
 * e rigorosa quanto ao conteudo — o que nao vier utilizavel simplesmente nao
 * aparece na tela, em vez de virar um campo vazio ou um erro.
 *
 * Classe separada do IaService para poder ser testada sem rede.
 */
@Component
public class LeitorDeSugestaoDePlano {

    /** Teto por lista: uma sugestao com 40 tecnicas nao ajuda ninguem. */
    private static final int MAX_ITENS = 8;
    private static final int MAX_TAMANHO_ITEM = 400;

    private final ObjectMapper objectMapper;

    public LeitorDeSugestaoDePlano(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public SugestaoPlanoResponse ler(String respostaBruta, String modelo) {
        JsonNode raiz = extrairJson(respostaBruta);

        JsonNode terapia = raiz.path("terapia");
        TerapiaSugerida sugerida = new TerapiaSugerida(
                texto(terapia, "modalidade"),
                texto(terapia, "objetivo"),
                lista(terapia, "tecnicas"),
                lista(terapia, "regioes"),
                texto(terapia, "duracaoSugerida"),
                texto(terapia, "justificativa"),
                lista(terapia, "pontosDeAtencao"),
                lista(terapia, "alternativas"));

        SugestaoPlanoResponse resposta = SugestaoPlanoResponse.de(
                texto(raiz, "frequencia"), sugerida, lista(raiz, "metas"), modelo);

        if (vazia(resposta)) {
            throw new IaIndisponivelException(
                    "A IA respondeu, mas sem conteúdo aproveitável. Tente novamente ou "
                    + "preencha o plano manualmente.");
        }
        return resposta;
    }

    /**
     * Isola o objeto JSON dentro da resposta. Cobre o caso comum de o modelo
     * cercar o JSON com ```json ... ``` ou escrever uma linha antes dele.
     */
    private JsonNode extrairJson(String bruto) {
        String texto = bruto == null ? "" : bruto.trim();

        int abre = texto.indexOf('{');
        int fecha = texto.lastIndexOf('}');
        if (abre < 0 || fecha <= abre) {
            throw new IaIndisponivelException(
                    "A IA respondeu em um formato inesperado. Tente novamente ou preencha "
                    + "o plano manualmente.");
        }

        try {
            return objectMapper.readTree(texto.substring(abre, fecha + 1));
        } catch (RuntimeException e) {
            // A causa tecnica fica no erro; o conteudo clinico nunca e logado.
            throw new IaIndisponivelException(
                    "A IA respondeu em um formato inesperado. Tente novamente ou preencha "
                    + "o plano manualmente.");
        }
    }

    private String texto(JsonNode no, String campo) {
        JsonNode valor = no.path(campo);
        if (!valor.isTextual()) {
            return null;
        }
        String limpo = valor.asString().trim();
        if (limpo.isEmpty()) {
            return null;
        }
        return limpo.length() > MAX_TAMANHO_ITEM ? limpo.substring(0, MAX_TAMANHO_ITEM) : limpo;
    }

    /**
     * Aceita tanto uma lista quanto uma string unica: modelos alternam entre
     * as duas formas, e recusar a segunda desperdicaria uma resposta boa.
     */
    private List<String> lista(JsonNode no, String campo) {
        JsonNode valor = no.path(campo);
        List<String> itens = new ArrayList<>();

        if (valor.isArray()) {
            for (JsonNode item : valor) {
                adicionar(itens, item.isTextual() ? item.asString() : null);
            }
        } else if (valor.isTextual()) {
            for (String parte : valor.asString().split("\\r?\\n|;")) {
                adicionar(itens, parte);
            }
        }
        return itens.size() > MAX_ITENS ? itens.subList(0, MAX_ITENS) : itens;
    }

    private void adicionar(List<String> itens, String valor) {
        if (valor == null) {
            return;
        }
        // Remove marcadores de lista que o modelo as vezes deixa no texto.
        String limpo = valor.trim().replaceFirst("^[-*•]\\s*", "").trim();
        if (limpo.isEmpty()) {
            return;
        }
        itens.add(limpo.length() > MAX_TAMANHO_ITEM ? limpo.substring(0, MAX_TAMANHO_ITEM) : limpo);
    }

    /** Sem frequencia, sem modalidade e sem metas, nao ha o que mostrar. */
    private boolean vazia(SugestaoPlanoResponse r) {
        TerapiaSugerida t = r.terapia();
        return r.frequencia() == null
                && r.metas().isEmpty()
                && t.modalidade() == null
                && t.objetivo() == null
                && t.tecnicas().isEmpty()
                && t.regioes().isEmpty()
                && t.justificativa() == null;
    }
}
