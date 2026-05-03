package com.yourconsultancy.template.saas.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Strongly-typed application configuration. Mirrors the {@code app.*}
 * section of application.yml. Use this instead of @Value for cleaner
 * tests and IDE support.
 */
@ConfigurationProperties(prefix = "app")
public record AppProperties(
        String clientId,
        Auth auth,
        Notifications notifications,
        AiGateway aiGateway,
        Files files
) {

    public record Auth(boolean disabled) {}

    public record Notifications(
            String baseUrl,
            String apiKey,
            int timeoutSeconds
    ) {
        public boolean isMock() {
            return baseUrl == null || baseUrl.isBlank() || "mock".equalsIgnoreCase(baseUrl);
        }
    }

    public record AiGateway(
            String baseUrl,
            String apiKey,
            int timeoutSeconds
    ) {
        public boolean isMock() {
            return baseUrl == null || baseUrl.isBlank() || "mock".equalsIgnoreCase(baseUrl);
        }
    }

    public record Files(
            String endpoint,
            String bucket,
            String accessKey,
            String secretKey,
            String publicBaseUrl
    ) {
        public boolean isConfigured() {
            return endpoint != null && !endpoint.isBlank();
        }
    }
}
