package com.swu.smartgrade.user.api.dto;

import jakarta.validation.constraints.NotBlank;

public record PasswordResetCodeRequest(
        @NotBlank(message = "请输入账号") String account,
        @NotBlank(message = "请输入绑定邮箱") String email
) {
    public PasswordResetCodeRequest {
        account = account == null ? null : account.trim();
        email = email == null ? null : email.trim();
    }
}
