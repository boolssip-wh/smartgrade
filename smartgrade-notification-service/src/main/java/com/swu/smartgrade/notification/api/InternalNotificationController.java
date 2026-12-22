package com.swu.smartgrade.notification.api;

import com.swu.smartgrade.common.api.ApiResponse;
import com.swu.smartgrade.common.api.TraceId;
import com.swu.smartgrade.notification.api.dto.CreateNotificationRequest;
import com.swu.smartgrade.notification.api.dto.NotificationView;
import com.swu.smartgrade.notification.api.dto.VerificationCodeMailRequest;
import com.swu.smartgrade.notification.api.dto.VerificationCodeMailResponse;
import com.swu.smartgrade.notification.application.NotificationApplicationService;
import com.swu.smartgrade.notification.application.SmsDispatchService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * A4/B2 内部接口：接收业务事件并写入站内通知。
 */
@RestController
@Tag(name = "C07 任务通知服务")
@RequestMapping("/internal/notifications")
public class InternalNotificationController {
    private final NotificationApplicationService service;
    private final SmsDispatchService smsDispatchService;

    public InternalNotificationController(NotificationApplicationService service,
                                          SmsDispatchService smsDispatchService) {
        this.service = service;
        this.smsDispatchService = smsDispatchService;
    }

    @PostMapping
    @Operation(operationId = "C07-1-01", summary = "供业务服务写入站内通知")
    public ApiResponse<NotificationView> create(@RequestBody CreateNotificationRequest request) {
        return ApiResponse.ok(service.create(request), TraceId.current());
    }

    @PostMapping("/events")
    @Operation(summary = "按事件编号幂等接收本地模式的任务事件")
    public ApiResponse<NotificationView> consume(@RequestBody com.swu.smartgrade.common.event.DomainEvent event) {
        return ApiResponse.ok(service.consume(event), TraceId.current());
    }

    @PostMapping("/verification-code")
    @Operation(operationId = "C07-1-02", summary = "发送注册、找回密码或换绑邮箱验证码")
    public ApiResponse<VerificationCodeMailResponse> verificationCode(
            @RequestBody VerificationCodeMailRequest request) {
        return ApiResponse.ok(smsDispatchService.sendVerificationCode(request), TraceId.current());
    }
}
