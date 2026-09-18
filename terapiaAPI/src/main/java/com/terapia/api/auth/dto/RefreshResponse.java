package com.terapia.api.auth.dto;

public record RefreshResponse(
        String accessToken,
        String refreshToken) {
}
