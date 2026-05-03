package com.yourconsultancy.template.saas.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.config.EnableMongoAuditing;

/**
 * Activates @CreatedDate / @LastModifiedDate on Mongo documents.
 */
@Configuration
@EnableMongoAuditing
public class MongoAuditingConfig {
}
