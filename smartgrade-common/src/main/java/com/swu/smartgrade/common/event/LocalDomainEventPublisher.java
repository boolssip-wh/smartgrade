package com.swu.smartgrade.common.event;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.http.client.SimpleClientHttpRequestFactory;

@Component
@Profile("!infra")
public class LocalDomainEventPublisher extends AfterCommitEventPublisher {
    private final RestClient client;
    public LocalDomainEventPublisher(
            @LoadBalanced RestClient.Builder loadBalancedBuilder,
            @Value("${NOTIFICATION_URL:http://smartgrade-notification-service}") String url,
            @Value("${SERVICE_TOKEN:local-service-token}") String token) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(2000);
        factory.setReadTimeout(3000);
        RestClient.Builder builder = url.contains("://smartgrade-notification-service")
                ? loadBalancedBuilder : RestClient.builder();
        client = builder.baseUrl(url).requestFactory(factory)
                .defaultHeader("X-Service-Token", token).build();
    }
    protected void send(DomainEvent event) {
        client.post().uri("/internal/notifications/events").body(event).retrieve().toBodilessEntity();
    }
}
