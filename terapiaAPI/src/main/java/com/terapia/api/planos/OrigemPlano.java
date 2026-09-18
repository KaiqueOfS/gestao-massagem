package com.terapia.api.planos;

/** Como o texto do plano chegou ao registro final salvo pela terapeuta. */
public enum OrigemPlano {
    /** Escrito pela terapeuta, sem uso de sugestao automatica. */
    MANUAL,
    /** Partiu de uma sugestao da IA que a terapeuta revisou antes de salvar. */
    SUGESTAO_IA_REVISADA
}
