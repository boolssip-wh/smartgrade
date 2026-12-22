package com.swu.smartgrade.user.config;

import com.swu.smartgrade.common.api.TraceId;
import feign.RequestInterceptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class FeignTraceConfiguration {
    @Bean
    RequestInterceptor feignTraceInterceptor(
            @Value("${SERVICE_TOKEN:local-service-token}") String serviceToken) {
        return template -> {
            template.header(TraceId.HEADER, TraceId.current());
            template.header("X-Service-Token", serviceToken);
        };
    }
}
