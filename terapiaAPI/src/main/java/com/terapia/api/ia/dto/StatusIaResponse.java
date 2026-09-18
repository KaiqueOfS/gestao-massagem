package com.terapia.api.ia.dto;

/**
 * A interface consulta isto para decidir se mostra o botao de sugestao.
 * Com a IA desligada, as telas continuam funcionando normalmente em modo
 * manual — nao ha erro nem tela quebrada.
 */
public record StatusIaResponse(boolean disponivel, String motivo) {}
