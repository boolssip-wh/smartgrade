package com.swu.smartgrade.notification.api.dto;

public record VerificationCodeMailRequest(
        Long teacherId,
        String email,
        String code,
        String purpose
) {
}
