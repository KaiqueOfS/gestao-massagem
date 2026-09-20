package com.terapia.api.ia.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Dados da avaliacao que alimentam a sugestao de plano.
 *
 * Só queixa e nível de dor são obrigatórios; o resto a terapeuta informa se
 * julgar útil. Nada aqui é lido do prontuário automaticamente: o que vai para
 * a IA é exatamente o que ela digitou nesta tela, e nada além disso.
 */
public record SugestaoPlanoRequest(
        @NotBlank(message = "Descreva a queixa principal para receber uma sugestão.")
        @Size(max = 2000, message = "Queixa longa demais (máximo 2000 caracteres).") String queixaPrincipal,

        @NotNull(message = "Nível de dor é obrigatório.")
        @Min(value = 0, message = "Nível de dor vai de 0 a 10.")
        @Max(value = 10, message = "Nível de dor vai de 0 a 10.") Integer nivelDor,

        @Size(max = 150, message = "Terapia indicada é longa demais.") String terapiaIndicada,

        @Size(max = 300, message = "Regiões do corpo: texto longo demais.") String regioesCorporais,

        @Size(max = 1000, message = "Sintomas: texto longo demais.") String sintomas,

        @Size(max = 150, message = "Frequência dos sintomas é longa demais.") String frequenciaSintomas,

        @Size(max = 2000, message = "Observações são longas demais.") String observacoes
) {}
