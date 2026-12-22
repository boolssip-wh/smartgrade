package com.swu.smartgrade.user.application;

import com.swu.smartgrade.common.api.BusinessException;

import java.util.Locale;
import java.util.regex.Pattern;

public final class EmailPolicy {
    public static final String REGEX =
            "^[A-Za-z0-9._%+-]+@qq\\.com$";
    private static final Pattern PATTERN = Pattern.compile(REGEX, Pattern.CASE_INSENSITIVE);

    private EmailPolicy() {
    }

    public static String normalize(String value) {
        String email = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
        if (email.length() > 254 || !PATTERN.matcher(email).matches()) {
            throw BusinessException.badRequest("请使用 QQ 邮箱绑定，格式如 name@qq.com");
        }
        return email;
    }
}
