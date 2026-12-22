package com.swu.smartgrade.user.api.dto;

public record LoginRequest(
        String username,
        String password
) {
    public LoginRequest {
        username = username == null ? null : username.trim();
    }
}
