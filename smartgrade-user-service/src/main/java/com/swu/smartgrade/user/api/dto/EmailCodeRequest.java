package com.swu.smartgrade.user.api.dto;

import jakarta.validation.constraints.NotBlank;

public record EmailCodeRequest(@NotBlank(message = "请输入新邮箱") String email) {
    public EmailCodeRequest {
        email = email == null ? null : email.trim();
    }
}
