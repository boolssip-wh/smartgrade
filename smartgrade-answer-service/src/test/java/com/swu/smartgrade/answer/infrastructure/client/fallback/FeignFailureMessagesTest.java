package com.swu.smartgrade.answer.infrastructure.client.fallback;

import org.junit.jupiter.api.Test;

import java.net.ConnectException;
import java.net.SocketTimeoutException;

import static org.assertj.core.api.Assertions.assertThat;

class FeignFailureMessagesTest {
    @Test
    void distinguishesConnectionAndReadTimeouts() {
        assertThat(FeignFailureMessages.describe("评分服务", new RuntimeException("connect timed out")))
                .isEqualTo("评分服务连接超时，请检查网络或服务地址。");
        assertThat(FeignFailureMessages.describe("评分服务", new SocketTimeoutException("Read timed out")))
                .isEqualTo("评分服务处理超时，请稍后重试。");
    }

    @Test
    void distinguishesConnectionFailureAndFallback() {
        assertThat(FeignFailureMessages.describe("评分规则服务", new ConnectException("Connection refused")))
                .isEqualTo("评分规则服务连接失败，请确认服务已经启动。");
        assertThat(FeignFailureMessages.describe("评分服务", new IllegalStateException("circuit open")))
                .isEqualTo("评分服务当前不可用或已熔断，请稍后重试。");
    }
}
