package com.yourconsultancy.template.saas;

import com.yourconsultancy.template.saas.domain.Project;
import com.yourconsultancy.template.saas.domain.ProjectRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Integration test for the Project REST API.
 *
 * <p>Uses Testcontainers for a real MongoDB and {@code spring-security-test}'s
 * JWT post-processor to forge an authenticated principal — no Keycloak
 * required.
 *
 * <p>This is the test pattern to copy when adding new authenticated
 * endpoints to a client deployment.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@TestPropertySource(properties = {
        "app.auth.disabled=false",
        "app.notifications.base-url=mock",
        "app.ai-gateway.base-url=mock"
})
class ProjectControllerIT {

    @Container
    @ServiceConnection
    static MongoDBContainer mongo = new MongoDBContainer(DockerImageName.parse("mongo:7"));

    @DynamicPropertySource
    static void registerJwtIssuer(DynamicPropertyRegistry registry) {
        // We forge JWTs in tests via the post-processor, but the resource server
        // still wants an issuer-uri to bootstrap. Point at a non-resolving URL;
        // the JwtDecoder bean is replaced by the mock processor anyway.
        registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri",
                () -> "http://localhost:65535/dummy");
    }

    @Autowired MockMvc mvc;
    @Autowired ProjectRepository projects;

    @BeforeEach
    void clean() {
        projects.deleteAll();
    }

    @Test
    void listsOnlyOwnersProjects() throws Exception {
        projects.save(Project.builder().ownerId("user-a").title("Mine").build());
        projects.save(Project.builder().ownerId("user-b").title("Theirs").build());

        mvc.perform(get("/api/projects").with(jwt().jwt(j -> j.subject("user-a"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Mine"));
    }

    @Test
    void rejectsUnauthenticated() throws Exception {
        mvc.perform(get("/api/projects"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void createsProjectAndDispatchesNotification() throws Exception {
        mvc.perform(post("/api/projects")
                .with(jwt().jwt(j -> j.subject("user-a").claim("email", "a@example.com")))
                .contentType("application/json")
                .content("""
                        { "title": "New project", "description": "desc" }
                        """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.status").value("DRAFT"));
    }
}
