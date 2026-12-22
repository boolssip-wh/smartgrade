package com.swu.smartgrade.notification.api.dto;

public record VerificationCodeMailResponse(
        String status,
        String demoCode
) {
}
