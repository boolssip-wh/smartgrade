package com.swu.smartgrade.user.api;

import com.swu.smartgrade.common.api.ApiResponse;
import com.swu.smartgrade.common.api.TraceId;
import com.swu.smartgrade.common.security.AuthPrincipal;
import com.swu.smartgrade.user.api.dto.CurrentUserResponse;
import com.swu.smartgrade.user.api.dto.LoginRequest;
import com.swu.smartgrade.user.api.dto.LoginResponse;
import com.swu.smartgrade.user.api.dto.PasswordResetCodeRequest;
import com.swu.smartgrade.user.api.dto.PasswordResetRequest;
import com.swu.smartgrade.user.api.dto.RegistrationCodeRequest;
import com.swu.smartgrade.user.api.dto.RegisterRequest;
import com.swu.smartgrade.user.api.dto.RegisterResponse;
import com.swu.smartgrade.user.api.dto.VerificationCodeResponse;
import com.swu.smartgrade.user.application.AuthApplicationService;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 教师注册、登录和当前身份读取。
 */
@RestController
@RequestMapping("/api/auth")
@Tag(name = "C01 身份与教师偏好服务")
public class AuthController {
    private final AuthApplicationService authApplicationService;

    public AuthController(AuthApplicationService authApplicationService) {
        this.authApplicationService = authApplicationService;
    }

    @PostMapping("/login")
    @Operation(operationId = "C01-1-01", summary = "教师登录")
    public ApiResponse<LoginResponse> login(@RequestBody LoginRequest request) {
        return ApiResponse.ok(authApplicationService.login(request), TraceId.current());
    }

    @PostMapping("/register")
    @Operation(operationId = "C01-1-02", summary = "注册教师或助教账号")
    public ApiResponse<RegisterResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ApiResponse.ok(authApplicationService.register(request), TraceId.current());
    }

    @PostMapping("/register-code")
    @Operation(operationId = "C01-1-03", summary = "发送注册邮箱验证码")
    public ApiResponse<VerificationCodeResponse> registerCode(
            @Valid @RequestBody RegistrationCodeRequest request) {
        return ApiResponse.ok(authApplicationService.sendRegistrationCode(request), TraceId.current());
    }

    @PostMapping("/password-reset-code")
    @Operation(operationId = "C01-1-04", summary = "发送找回密码邮箱验证码")
    public ApiResponse<VerificationCodeResponse> passwordResetCode(
            @Valid @RequestBody PasswordResetCodeRequest request) {
        return ApiResponse.ok(authApplicationService.sendPasswordResetCode(request), TraceId.current());
    }

    @PostMapping("/password-reset")
    @Operation(operationId = "C01-1-05", summary = "通过邮箱验证码重新设置密码")
    public ApiResponse<Void> passwordReset(@Valid @RequestBody PasswordResetRequest request) {
        authApplicationService.resetPassword(request);
        return ApiResponse.ok(null, TraceId.current());
    }

    @GetMapping("/me")
    @Operation(operationId = "C01-2-01", summary = "读取当前教师身份")
    public ApiResponse<CurrentUserResponse> me(@RequestHeader("Authorization") String authorization) {
        return ApiResponse.ok(authApplicationService.me(AuthPrincipal.required().userId(), authorization), TraceId.current());
    }
}
