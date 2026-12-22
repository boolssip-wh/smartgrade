package com.swu.smartgrade.user.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record EmailChangeRequest(
        @NotBlank(message = "请输入新邮箱") String email,
        @NotBlank(message = "请输入验证码")
        @Pattern(regexp = "\\d{6}", message = "验证码须为6位数字") String code
) {
    public EmailChangeRequest {
        email = email == null ? null : email.trim();
        code = code == null ? null : code.trim();
    }
}
