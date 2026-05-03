package com.yourconsultancy.template.saas.integration.ai;

import com.yourconsultancy.template.saas.config.AppProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Client for the shared AI Gateway service.
 *
 * <p>The gateway abstracts away LLM provider choice (OpenAI, Anthropic,
 * etc.), holds API keys centrally, manages prompt templates, and enforces
 * per-client rate limits and budget caps.
 *
 * <p>Domain code calls {@code aiGateway.complete(...)} with a template ID
 * and a conversation; the gateway looks up the system prompt + client
 * context, calls the underlying LLM, and returns a completion.
 */
public interface AiGatewayClient {

    AiCompletion complete(AiCompletionRequest request);

    record AiCompletionRequest(
            String template,
            List<Message> messages,
            Integer maxTokens,
            Map<String, Object> extraContext
    ) {}

    record Message(String role, String content) {}

    record AiCompletion(
            String completion,
            String requestId,
            Usage usage
    ) {}

    record Usage(int inputTokens, int outputTokens) {}

    @Slf4j
    @Configuration
    class AiGatewayConfig {

        @Bean
        public AiGatewayClient aiGatewayClient(AppProperties props) {
            if (props.aiGateway().isMock()) {
                log.warn("AI Gateway in MOCK mode — completions will be canned responses");
                return new MockAiGatewayClient();
            }

            var http = RestClient.builder()
                    .baseUrl(props.aiGateway().baseUrl())
                    .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + props.aiGateway().apiKey())
                    .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                    .build();

            var clientId = props.clientId();

            return request -> {
                Map<String, Object> body = new HashMap<>();
                body.put("template", request.template());
                body.put("client_id", clientId);
                body.put("messages", request.messages());
                if (request.maxTokens() != null) body.put("max_tokens", request.maxTokens());
                if (request.extraContext() != null) body.put("context", request.extraContext());

                @SuppressWarnings("unchecked")
                Map<String, Object> response = http.post()
                        .uri("/v1/complete")
                        .body(body)
                        .retrieve()
                        .body(Map.class);

                if (response == null) throw new RuntimeException("AI Gateway returned no response");

                @SuppressWarnings("unchecked")
                Map<String, Object> usage =
                        (Map<String, Object>) response.getOrDefault("usage", Map.of());

                return new AiCompletion(
                        (String) response.get("completion"),
                        (String) response.get("request_id"),
                        new Usage(
                                ((Number) usage.getOrDefault("input_tokens", 0)).intValue(),
                                ((Number) usage.getOrDefault("output_tokens", 0)).intValue()
                        )
                );
            };
        }
    }

    /**
     * Mock that returns a canned response. Used in local development.
     */
    @Slf4j
    class MockAiGatewayClient implements AiGatewayClient {
        @Override
        public AiCompletion complete(AiCompletionRequest request) {
            log.info("[MOCK AI] template={} messages={}", request.template(), request.messages().size());
            return new AiCompletion(
                    "This is a mock response from the AI Gateway for template '"
                            + request.template() + "'. Configure AI_GATEWAY_URL to enable real completions.",
                    "mock_" + UUID.randomUUID(),
                    new Usage(50, 30)
            );
        }
    }
}
