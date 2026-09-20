package com.terapia.api.ia.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SugestaoTecnicasRequest(
        @NotBlank(message = "Descreva a queixa do paciente para receber uma sugestão.")
        @Size(max = 2000, message = "Queixa longa demais (máximo 2000 caracteres).") String queixa,
        @Size(max = 150, message = "Terapia indicada é longa demais.") String terapiaIndicada
) {}
