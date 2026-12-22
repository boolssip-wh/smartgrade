package com.swu.smartgrade.user.api.dto;

public record VerificationCodeResponse(
        boolean sent,
        int expiresInSeconds,
        String demoCode
) {
}
