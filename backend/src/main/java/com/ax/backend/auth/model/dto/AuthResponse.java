package com.ax.backend.auth.model.dto;

public record AuthResponse(
    String accessToken,
    String refreshToken
) {}


