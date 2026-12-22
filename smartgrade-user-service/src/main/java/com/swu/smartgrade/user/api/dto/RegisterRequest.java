package com.swu.smartgrade.user.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record RegisterRequest(
        @NotBlank(message = "请输入账号")
        @Pattern(regexp = "[A-Za-z0-9_]{4,32}", message = "账号须为4至32位字母、数字或下划线")
        String username,
        @NotBlank(message = "请输入姓名")
        @Pattern(regexp = "\\p{IsHan}{2,10}", message = "姓名须为2至10个汉字")
        String displayName,
        @NotBlank(message = "请输入密码")
        @Pattern(regexp = "(?=.{8,20}$)(?=.*[A-Za-z])(?=.*[0-9])\\S+",
                message = "密码须为8至20位，包含字母和数字且不得含空格")
        String password,
        @NotBlank(message = "请再次输入密码")
        String confirmPassword,
        @NotBlank(message = "请输入邮箱")
        String email,
        @NotBlank(message = "请输入邮箱验证码")
        @Pattern(regexp = "\\d{6}", message = "邮箱验证码须为6位数字")
        String emailCode,
        @NotBlank(message = "请选择身份")
        @Pattern(regexp = "TEACHER|ASSISTANT", message = "只能注册教师或助教身份")
        String role
) {
    public RegisterRequest {
        username = username == null ? null : username.trim();
        displayName = displayName == null ? null : displayName.trim();
        email = email == null ? null : email.trim();
        emailCode = emailCode == null ? null : emailCode.trim();
    }
}
