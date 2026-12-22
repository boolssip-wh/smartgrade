package com.swu.smartgrade.user.api;

import com.swu.smartgrade.common.api.ApiResponse;
import com.swu.smartgrade.common.api.TraceId;
import com.swu.smartgrade.common.security.AuthPrincipal;
import com.swu.smartgrade.user.api.dto.EmailChangeRequest;
import com.swu.smartgrade.user.api.dto.EmailCodeRequest;
import com.swu.smartgrade.user.api.dto.NotificationChannelView;
import com.swu.smartgrade.user.api.dto.VerificationCodeResponse;
import com.swu.smartgrade.user.application.EmailVerificationService;
import com.swu.smartgrade.user.application.NotificationChannelApplicationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/teachers/me/email")
@Tag(name = "C01 身份与教师偏好服务")
public class TeacherEmailController {
    private final EmailVerificationService verificationService;
    private final NotificationChannelApplicationService channels;

    public TeacherEmailController(EmailVerificationService verificationService,
                                  NotificationChannelApplicationService channels) {
        this.verificationService = verificationService;
        this.channels = channels;
    }

    @PostMapping("/code")
    @Operation(operationId = "C01-6-01", summary = "发送换绑邮箱验证码")
    public ApiResponse<VerificationCodeResponse> sendCode(@Valid @RequestBody EmailCodeRequest request) {
        AuthPrincipal principal = AuthPrincipal.required();
        return ApiResponse.ok(verificationService.sendEmailChangeCode(principal, request.email()),
                TraceId.current());
    }

    @PutMapping
    @Operation(operationId = "C01-6-02", summary = "验证并更换绑定邮箱")
    public ApiResponse<NotificationChannelView> change(@Valid @RequestBody EmailChangeRequest request) {
        AuthPrincipal principal = AuthPrincipal.required();
        if (!principal.isTeacher()) {
            throw com.swu.smartgrade.common.api.BusinessException.forbidden("仅教师可以更换绑定邮箱");
        }
        verificationService.verify(request.email(), EmailVerificationService.CHANGE_EMAIL,
                request.code(), principal.userId(), principal.username());
        return ApiResponse.ok(channels.bindVerifiedEmail(principal.userId(), request.email()),
                TraceId.current());
    }
}
