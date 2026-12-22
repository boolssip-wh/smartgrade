package com.swu.smartgrade.user.api.dto;

import jakarta.validation.constraints.NotNull;

public record NotificationEnabledRequest(
        @NotNull(message = "通知开关不能为空")
        Boolean enabled
) {
}
