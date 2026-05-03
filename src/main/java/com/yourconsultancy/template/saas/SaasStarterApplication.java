package com.yourconsultancy.template.saas;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * Spring Boot SaaS Starter — Application Entry Point
 *
 * <p>This is the workhorse template for custom business applications. It's a
 * modular monolith: domain logic stays in this one deployable, but it
 * delegates cross-cutting concerns (mail, auth, AI, file storage) to the
 * shared services tier via thin client beans.
 *
 * <p>See INTEGRATIONS.md for the full description of how this template
 * interfaces with Keycloak, the Notification Service, the AI Gateway, and
 * Mailcow.
 */
@SpringBootApplication
@EnableAsync
public class SaasStarterApplication {

    public static void main(String[] args) {
        SpringApplication.run(SaasStarterApplication.class, args);
    }
}
