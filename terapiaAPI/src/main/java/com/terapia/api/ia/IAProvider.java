package com.terapia.api.ia;

import java.util.Map;

/**
 * O que o IaService precisa de um modelo de linguagem — e nada alem disso.
 *
 * A fronteira e deliberada: aqui mora apenas a comunicacao com o provedor.
 * Prompt clinico, regra de seguranca, teto de chamadas por hora, montagem
 * dos dados e leitura do resultado continuam no IaService e no
 * LeitorDeSugestaoDePlano, que e onde sempre estiveram. Trocar de provedor
 * nao pode significar reescrever regra clinica em dois lugares.
 *
 * Implementacoes atuais:
 *   AnthropicProvider (ClaudeClient) — provedor original, preservado
 *   GroqProvider                     — API OpenAI-compativel
 *
 * A selecao e por configuracao (ia.provedor), nunca por codigo.
 */
public interface IAProvider {

    /** Ha credencial para este provedor? Sem ela a IA fica desligada e a tela opera em modo manual. */
    boolean configurado();

    /** Modelo em uso, devolvido junto da sugestao para a terapeuta saber o que gerou o texto. */
    String getModelo();

    /** Houve falha recente o bastante para o healthcheck reportar degradacao. */
    boolean degradado();

    /** Geracao de texto livre. Qualquer falha vira IaIndisponivelException. */
    String completar(String instrucaoSistema, String prompt, int tetoDeTokens);

    /**
     * Geracao com contrato de saida (JSON Schema).
     *
     * O padrao ignora o esquema e cai na geracao livre: e exatamente o que a
     * Anthropic faz hoje, e o LeitorDeSugestaoDePlano ja e tolerante o
     * bastante para isso. Provedores que sabem impor o formato — o Groq impoe
     * por constrained decoding — sobrescrevem este metodo e devolvem JSON
     * garantido, o que torna a leitura mais confiavel sem mudar o parser.
     */
    default String completarEstruturado(String instrucaoSistema, String prompt,
            int tetoDeTokens, Map<String, Object> esquema) {
        return completar(instrucaoSistema, prompt, tetoDeTokens);
    }
}
