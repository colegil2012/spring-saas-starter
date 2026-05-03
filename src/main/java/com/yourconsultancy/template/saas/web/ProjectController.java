package com.yourconsultancy.template.saas.web;

import com.yourconsultancy.template.saas.domain.Project;
import com.yourconsultancy.template.saas.domain.ProjectRepository;
import com.yourconsultancy.template.saas.integration.notifications.NotificationClient;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.Map;

/**
 * Sample REST controller demonstrating:
 * <ul>
 *   <li>JWT-authenticated endpoints (subject pulled from token)
 *   <li>Bean validation on request bodies
 *   <li>MongoDB persistence
 *   <li>Notification Service integration on a domain event
 * </ul>
 */
@Slf4j
@RestController
@RequestMapping("/api/projects")
@RequiredArgsConstructor
public class ProjectController {

    private final ProjectRepository projects;
    private final NotificationClient notifications;

    @GetMapping
    public Page<Project> list(
            @AuthenticationPrincipal Jwt principal,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return projects.findByOwnerId(principal.getSubject(), PageRequest.of(page, size));
    }

    @GetMapping("/{id}")
    public ResponseEntity<Project> get(
            @AuthenticationPrincipal Jwt principal,
            @PathVariable String id
    ) {
        return projects.findById(id)
                .filter(p -> p.getOwnerId().equals(principal.getSubject()))
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping
    public ResponseEntity<Project> create(
            @AuthenticationPrincipal Jwt principal,
            @Valid @RequestBody CreateProjectRequest req
    ) {
        var saved = projects.save(Project.builder()
                .ownerId(principal.getSubject())
                .title(req.title())
                .description(req.description())
                .status(Project.Status.DRAFT)
                .build());

        // Demonstrate Notification Service usage on domain event
        notifications.send(NotificationClient.NotificationRequest.email(
                principal.getClaim("email"),
                "project_created",
                Map.of(
                        "title", saved.getTitle(),
                        "projectId", saved.getId()
                )
        ));

        log.info("Created project {} for user {}", saved.getId(), principal.getSubject());
        return ResponseEntity.created(URI.create("/api/projects/" + saved.getId())).body(saved);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal Jwt principal,
            @PathVariable String id
    ) {
        return projects.findById(id)
                .filter(p -> p.getOwnerId().equals(principal.getSubject()))
                .map(p -> {
                    projects.delete(p);
                    return ResponseEntity.status(HttpStatus.NO_CONTENT).<Void>build();
                })
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    public record CreateProjectRequest(
            @NotBlank @Size(min = 2, max = 120) String title,
            @Size(max = 4000) String description
    ) {}
}
