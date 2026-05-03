package com.yourconsultancy.template.saas.integration.notifications;

import com.yourconsultancy.template.saas.config.AppProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.Map;

/**
 * Real HTTP client for the Notification Service.
 *
 * <p>Activated when {@code app.notifications.base-url} is set to a real
 * URL (anything other than empty or "mock"). When mock-mode is active,
 * {@link MockNotificationClient} is used instead.
 */
@Slf4j
@Configuration
public class HttpNotificationClient {

    @Bean
    @ConditionalOnProperty(name = "app.notifications.base-url", matchIfMissing = false)
    public NotificationClient notificationClient(AppProperties props) {
        if (props.notifications().isMock()) {
            log.warn("Notification Service is in MOCK mode — messages will be logged, not sent");
            return new MockNotificationClient();
        }

        var http = RestClient.builder()
                .baseUrl(props.notifications().baseUrl())
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + props.notifications().apiKey())
                .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .build();

        var clientId = props.clientId();
        var timeout = Duration.ofSeconds(props.notifications().timeoutSeconds());

        return request -> {
            log.debug("Sending notification: template={} to={}", request.template(), request.to());
            try {
                @SuppressWarnings("unchecked")
                Map<String, Object> body = http.post()
                        .uri("/v1/notify")
                        .body(Map.of(
                                "channel", request.channel().name().toLowerCase(),
                                "template", request.template(),
                                "to", request.to(),
                                "client_id", clientId,
                                "vars", request.vars() == null ? Map.of() : request.vars()
                        ))
                        .retrieve()
                        .body(Map.class);

                String requestId = body == null ? null : (String) body.get("request_id");
                log.info("Notification sent: requestId={} template={}", requestId, request.template());
                return requestId;
            } catch (Exception e) {
                log.error("Notification send failed: template={} to={}", request.template(), request.to(), e);
                throw new NotificationException("Failed to send notification", e);
            }
        };
    }

    public static class NotificationException extends RuntimeException {
        public NotificationException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
