package com.terapia.api.clientes.dto;

/**
 * Formato aceito para telefone. Deliberadamente frouxo: o objetivo e recusar
 * "abc" e "123", nao impor um padrao nacional. Aceita digitos com espacos,
 * parenteses, hifen, ponto e "+" (DDI), com 8 a 15 digitos no total — cobre
 * "(11) 98888-1234", "11988881234", "+55 11 98888-1234" e numeros de fora.
 * Vazio e permitido: o campo e opcional.
 */
final class Telefone {

    static final String REGEX = "^$|^(?=(?:\\D*\\d){8,15}\\D*$)[+()\\d\\s.-]+$";
    static final String MENSAGEM = "Telefone inválido. Use apenas números, espaços, ( ) - + e entre 8 e 15 dígitos.";

    private Telefone() {}
}
