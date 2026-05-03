package com.yourconsultancy.template.saas.domain;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/**
 * Sample domain entity: a customer "project" or "job" — generic enough to
 * stand in for the kind of thing you'll model in most SaaS apps.
 *
 * <p>Replace this with the real domain when productizing for a specific
 * client. The patterns demonstrated here (auditing, indexed fields,
 * validation, builder) carry over.
 */
@Document(collection = "projects")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Project {

    @Id
    private String id;

    /** Owner — references a Keycloak user subject. */
    @Indexed
    @NotBlank
    private String ownerId;

    @NotBlank
    @Size(min = 2, max = 120)
    private String title;

    @Size(max = 4000)
    private String description;

    @Indexed
    private Status status;

    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;

    public enum Status {
        DRAFT, ACTIVE, ON_HOLD, COMPLETED, ARCHIVED
    }
}
