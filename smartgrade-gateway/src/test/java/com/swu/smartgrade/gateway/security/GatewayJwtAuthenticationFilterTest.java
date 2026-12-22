package com.swu.smartgrade.gateway.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class GatewayJwtAuthenticationFilterTest {
    private final GatewayJwtAuthenticationFilter filter = new GatewayJwtAuthenticationFilter(
            "smartgrade-platform-demo-secret-key-2026-change-me",
            "local-gateway-token",
            new ObjectMapper());

    @Test
    void publicAuthEndpointsPassGatewayWithoutJwt() {
        for (String path : List.of(
                "/api/auth/login",
                "/api/auth/register",
                "/api/auth/register-code",
                "/api/auth/password-reset-code",
                "/api/auth/password-reset")) {
            MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.post(path).build());
            AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();

            filter.filter(exchange, request -> {
                forwarded.set(request);
                return Mono.empty();
            }).block();

            assertThat(forwarded.get()).isNotNull();
            assertThat(forwarded.get().getRequest().getHeaders().getFirst("X-Gateway-Token"))
                    .isEqualTo("local-gateway-token");
            assertThat(forwarded.get().getRequest().getHeaders().getFirst("X-Trace-Id")).isNotBlank();
        }
    }

    @Test
    void protectedEndpointStillRejectsMissingJwt() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/teachers/me/notification-channel").build());
        AtomicBoolean forwarded = new AtomicBoolean();

        filter.filter(exchange, request -> {
            forwarded.set(true);
            return Mono.empty();
        }).block();

        assertThat(forwarded).isFalse();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(exchange.getResponse().getBodyAsString().block()).contains("40100");
    }
}
