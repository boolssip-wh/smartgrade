package com.swu.smartgrade.common.web;

import com.swu.smartgrade.common.api.TraceId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GlobalExceptionHandlerTest {
    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @AfterEach
    void clearTrace() {
        TraceId.clear();
    }

    @Test
    void databaseConnectionFailurePointsToDatabaseAndKeepsTraceId() {
        TraceId.ensure("db-outage-test");
        var response = handler.handleOther(new RuntimeException(new SQLException("connection refused", "08006")));

        assertEquals(503, response.getStatusCode().value());
        assertEquals(50300, response.getBody().code());
        assertTrue(response.getBody().message().contains("数据库连接不可用"));
        assertEquals("db-outage-test", response.getBody().traceId());
    }

    @Test
    void unrelatedFailureRemainsGeneric() {
        var response = handler.handleOther(new IllegalStateException("other failure"));

        assertEquals(500, response.getStatusCode().value());
        assertEquals("服务端内部错误", response.getBody().message());
    }
}
