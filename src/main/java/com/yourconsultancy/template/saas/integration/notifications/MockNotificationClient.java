package com.yourconsultancy.template.saas.integration.notifications;

import lombok.extern.slf4j.Slf4j;

import java.util.UUID;

/**
 * Mock implementation that just logs the notification. Used in local
 * development when the Notification Service isn't running.
 *
 * <p>Selected automatically when {@code app.notifications.base-url} is
 * unset or set to "mock".
 */
@Slf4j
public class MockNotificationClient implements NotificationClient {

    @Override
    public String send(NotificationRequest request) {
        String id = "mock_" + UUID.randomUUID();
        log.info("[MOCK NOTIFICATION] id={} channel={} template={} to={} vars={}",
                id, request.channel(), request.template(), request.to(), request.vars());
        return id;
    }
}
