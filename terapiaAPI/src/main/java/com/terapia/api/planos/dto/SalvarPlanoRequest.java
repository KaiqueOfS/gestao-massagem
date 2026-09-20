package com.terapia.api.planos.dto;

import com.terapia.api.planos.OrigemPlano;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record SalvarPlanoRequest(
        @NotBlank(message = "Queixa principal é obrigatória.")
        @Size(max = 5000, message = "Queixa principal é longa demais.") String queixaPrincipal,
        @NotNull(message = "Nível de dor é obrigatório.")
        @Min(value = 0, message = "Nível de dor vai de 0 a 10.")
        @Max(value = 10, message = "Nível de dor vai de 0 a 10.") Integer nivelDor,
        @Size(max = 100, message = "Frequência recomendada é longa demais.") String frequenciaRecomendada,
        @Size(max = 150, message = "Terapia indicada é longa demais.") String terapiaIndicada,
        @Size(max = 2000, message = "Metas são longas demais.") String metas,
        @Size(max = 8000, message = "Texto do plano é longo demais.") String planoTexto,
        /**
         * Informado pela interface: SUGESTAO_IA_REVISADA quando o texto partiu
         * de uma sugestao que a terapeuta revisou. Ausente equivale a MANUAL.
         */
        OrigemPlano origem
) {}
