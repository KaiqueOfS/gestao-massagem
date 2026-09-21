package com.terapia.api.common.exception;

/**
 * Uma dependencia de infraestrutura (hoje, o banco) nao respondeu.
 *
 * Existe para separar duas coisas que o sistema confundia: "voce nao esta
 * autenticada" e "o sistema nao consegue verificar quem voce e agora". A
 * primeira e 401 e derruba a sessao; a segunda e 503 e a sessao continua
 * valida — quando o banco voltar, o mesmo token funciona.
 */
public class DependenciaIndisponivelException extends RuntimeException {

    public DependenciaIndisponivelException(String mensagem, Throwable causa) {
        super(mensagem, causa);
    }
}
