package com.swu.smartgrade.user.infrastructure.client;

import com.swu.smartgrade.common.api.ApiResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

@FeignClient(name = "smartgrade-notification-service")
public interface NotificationClient {
    @PostMapping("/internal/notifications/verification-code")
    ApiResponse<MailResult> sendVerificationCode(@RequestBody MailRequest request);

    record MailRequest(Long teacherId, String email, String code, String purpose) {
    }

    record MailResult(String status, String demoCode) {
    }
}
