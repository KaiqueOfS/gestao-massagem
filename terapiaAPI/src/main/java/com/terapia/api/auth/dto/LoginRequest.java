package com.terapia.api.auth.dto;

import jakarta.validation.constraints.NotBlank;

public record LoginRequest(
        @NotBlank(message = "Email e obrigatorio.") String email,
        @NotBlank(message = "Senha e obrigatoria.") String senha) {
}
