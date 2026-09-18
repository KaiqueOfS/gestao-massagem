package com.terapia.api.ia;

/**
 * A IA e um apoio opcional. Sempre que ela falha — chave ausente, timeout,
 * erro do provedor, resposta invalida — a aplicacao devolve este erro e
 * continua inteiramente utilizavel: a terapeuta escreve o registro a mao.
 */
public class IaIndisponivelException extends RuntimeException {
    public IaIndisponivelException(String message) {
        super(message);
    }
}
