package com.yourconsultancy.template.saas.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Activates {@link AppProperties} binding. Kept separate from the main
 * application class so it can be excluded in slice tests.
 */
@Configuration
@EnableConfigurationProperties(AppProperties.class)
public class ConfigurationPropertiesConfig {
}
