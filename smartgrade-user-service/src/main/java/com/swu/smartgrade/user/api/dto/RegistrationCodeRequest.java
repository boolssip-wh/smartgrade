package com.swu.smartgrade.user.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record RegistrationCodeRequest(
        @NotBlank(message = "请输入账号")
        @Pattern(regexp = "[A-Za-z0-9_]{4,32}", message = "账号须为4至32位字母、数字或下划线")
        String username,
        @NotBlank(message = "请输入邮箱")
        String email
) {
    public RegistrationCodeRequest {
        username = username == null ? null : username.trim();
        email = email == null ? null : email.trim();
    }
}
