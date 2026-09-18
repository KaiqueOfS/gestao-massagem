package com.terapia.api.ia.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SugestaoTecnicasRequest(
        @NotBlank(message = "Descreva a queixa do paciente para receber uma sugestao.")
        @Size(max = 2000, message = "Queixa longa demais (maximo 2000 caracteres).") String queixa,
        @Size(max = 150, message = "Terapia indicada e longa demais.") String terapiaIndicada
) {}
