package com.terapia.api.auth.dto;

public record LoginResponse(
        String accessToken,
        String refreshToken,
        String nome,
        String email) {
}
