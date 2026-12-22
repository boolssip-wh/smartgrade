package com.swu.smartgrade.user.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record PasswordResetRequest(
        @NotBlank(message = "请输入账号") String account,
        @NotBlank(message = "请输入绑定邮箱") String email,
        @NotBlank(message = "请输入验证码")
        @Pattern(regexp = "\\d{6}", message = "验证码须为6位数字") String code,
        @NotBlank(message = "请输入新密码")
        @Pattern(regexp = "(?=.{8,20}$)(?=.*[A-Za-z])(?=.*[0-9])\\S+",
                message = "密码须为8至20位，包含字母和数字且不得含空格") String newPassword,
        @NotBlank(message = "请再次输入新密码") String confirmPassword
) {
    public PasswordResetRequest {
        account = account == null ? null : account.trim();
        email = email == null ? null : email.trim();
        code = code == null ? null : code.trim();
    }
}
