package com.swu.smartgrade.answer.infrastructure.client.fallback;

import java.util.Locale;

/**
 * C3 错误传播：把 Feign 的底层异常转换为稳定、可理解的中文响应。
 * 技术堆栈仍写入日志和 Trace，不直接暴露给页面。
 */
final class FeignFailureMessages {
    private FeignFailureMessages() {
    }

    static String describe(String serviceName, Throwable cause) {
        Throwable root = rootCause(cause);
        String raw = root == null || root.getMessage() == null ? "" : root.getMessage();
        String normalized = raw.toLowerCase(Locale.ROOT);

        if (normalized.contains("connect timed out")
                || normalized.contains("connection timed out")
                || normalized.contains("connecttimeout")
                || (root != null && root.getClass().getSimpleName().contains("ConnectTimeout"))) {
            return serviceName + "连接超时，请检查网络或服务地址。";
        }
        if (normalized.contains("read timed out")
                || normalized.contains("readtimeout")
                || (root != null && root instanceof java.net.SocketTimeoutException)) {
            return serviceName + "处理超时，请稍后重试。";
        }
        if (normalized.contains("connection refused")
                || normalized.contains("connectexception")
                || (root != null && root instanceof java.net.ConnectException)) {
            return serviceName + "连接失败，请确认服务已经启动。";
        }
        return serviceName + "当前不可用或已熔断，请稍后重试。";
    }

    private static Throwable rootCause(Throwable cause) {
        Throwable current = cause;
        while (current != null && current.getCause() != null) {
            current = current.getCause();
        }
        return current;
    }
}
