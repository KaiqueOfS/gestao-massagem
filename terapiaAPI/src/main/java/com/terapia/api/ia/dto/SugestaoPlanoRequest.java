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
        @NotBlank(message = "Descreva a queixa principal para receber uma sugestao.")
        @Size(max = 2000, message = "Queixa longa demais (maximo 2000 caracteres).") String queixaPrincipal,

        @NotNull(message = "Nivel de dor e obrigatorio.")
        @Min(value = 0, message = "Nivel de dor vai de 0 a 10.")
        @Max(value = 10, message = "Nivel de dor vai de 0 a 10.") Integer nivelDor,

        @Size(max = 150, message = "Terapia indicada e longa demais.") String terapiaIndicada,

        @Size(max = 300, message = "Regioes do corpo e longo demais.") String regioesCorporais,

        @Size(max = 1000, message = "Sintomas e longo demais.") String sintomas,

        @Size(max = 150, message = "Frequencia dos sintomas e longa demais.") String frequenciaSintomas,

        @Size(max = 2000, message = "Observacoes sao longas demais.") String observacoes
) {}
