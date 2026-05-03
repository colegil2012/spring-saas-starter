package com.yourconsultancy.template.saas.integration.notifications;

import java.util.Map;

/**
 * Client for the shared Notification Service.
 *
 * <p>This is the only abstraction the rest of the application uses to
 * send mail, SMS, or push. Domain code calls
 * {@code notify.send(...)} — never JavaMailSender directly. This way:
 *
 * <ul>
 *   <li>Mail backends (Mailcow, SES, Postmark) can be swapped without
 *       changing domain code.
 *   <li>Templates are managed centrally in the Notification Service,
 *       not scattered across client deployments.
 *   <li>Bounce / complaint handling is centralized.
 * </ul>
 *
 * @see com.yourconsultancy.template.saas.integration.notifications.HttpNotificationClient
 * @see com.yourconsultancy.template.saas.integration.notifications.MockNotificationClient
 */
public interface NotificationClient {

    /**
     * Send a notification using a template registered in the
     * Notification Service.
     *
     * @param request the notification request
     * @return a request ID for log correlation
     */
    String send(NotificationRequest request);

    /**
     * Notification payload — channel-agnostic. The Notification Service
     * routes by {@code channel} to the appropriate backend.
     */
    record NotificationRequest(
            Channel channel,
            String template,
            String to,
            Map<String, Object> vars
    ) {
        public static NotificationRequest email(String to, String template, Map<String, Object> vars) {
            return new NotificationRequest(Channel.EMAIL, template, to, vars);
        }
        public static NotificationRequest sms(String to, String template, Map<String, Object> vars) {
            return new NotificationRequest(Channel.SMS, template, to, vars);
        }
    }

    enum Channel { EMAIL, SMS, PUSH }
}
