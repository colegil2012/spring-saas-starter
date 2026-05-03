# Architecture — springboot-saas-starter

## Overview

A modular monolith. One deployable per client, all domain logic in this codebase, cross-cutting concerns delegated to the shared services tier via thin HTTP clients.

This is intentional: true microservices per client multiply ops load (per-client K8s manifests, per-client deployments, per-client log streams) without delivering value at the scales you'll be operating at. A modular monolith with shared services hits the sweet spot.

## Layering

```
┌─────────────────────────────────────────────────────────┐
│  web/         REST controllers, Thymeleaf controllers   │
│               DTOs, request/response shapes             │
├─────────────────────────────────────────────────────────┤
│  domain/      Entities, repositories, domain services   │
│               Business logic lives here                 │
├─────────────────────────────────────────────────────────┤
│  integration/ HTTP clients to shared services           │
│               (notifications, ai, ...)                  │
├─────────────────────────────────────────────────────────┤
│  config/      Spring config, security, properties       │
└─────────────────────────────────────────────────────────┘
```

**Rule of thumb**: dependencies flow downward. `web/` depends on `domain/` depends on `integration/`. Never the reverse. `config/` is referenced everywhere; that's fine.

## Request flow — authenticated REST call

```
Client (browser / mobile / curl)
   │
   │ Authorization: Bearer <jwt>
   ▼
┌──────────────────────────────────────────────────────┐
│  Spring Security filter chain                        │
│   - BearerTokenAuthenticationFilter                  │
│   - JwtDecoder (via JWKS, cached)                    │
│   - JwtAuthenticationConverter (maps realm roles)    │
└──────────────────────────────────────────────────────┘
   │ Authentication populated
   ▼
┌──────────────────────────────────────────────────────┐
│  ProjectController                                   │
│   @AuthenticationPrincipal Jwt principal             │
│   - validates request body (Bean Validation)         │
│   - calls domain layer                               │
└──────────────────────────────────────────────────────┘
   │
   ▼
┌──────────────────────────────────────────────────────┐
│  Domain                                              │
│   - ProjectRepository.save()  → MongoDB              │
│   - notifications.send(...)   → Notification Service │
└──────────────────────────────────────────────────────┘
   │
   ▼
┌──────────────────────────────────────────────────────┐
│  Response                                            │
│   201 Created                                        │
│   Location: /api/projects/{id}                       │
│   Body: Project JSON                                 │
└──────────────────────────────────────────────────────┘
```

## Security model

### Authentication
JWT bearer tokens. The app is a stateless OAuth2 Resource Server — no session, no cookies, no CSRF (CSRF is disabled in `SecurityConfig` since there are no cookie-based auth paths).

### Authorization
Realm roles from Keycloak become Spring `ROLE_*` authorities. Two patterns:

```java
// 1. Filter chain rule
.requestMatchers("/api/admin/**").hasRole("ADMIN")

// 2. Method security (add @EnableMethodSecurity to enable)
@PreAuthorize("hasRole('ADMIN')")
public void deleteAllProjects() { ... }
```

### Per-resource authorization

Owner-checks happen in controller code:
```java
projects.findById(id)
    .filter(p -> p.getOwnerId().equals(principal.getSubject()))
    .map(...)
```

For more elaborate rules, lift to a domain service or use Spring Security's `@PostAuthorize`.

### Dev bypass

`AUTH_DISABLED=true` swaps the filter chain to permit-all. Used by:
- Local dev where you don't want to run Keycloak
- CI builds before tests forge their own JWTs

**Production deployments must NEVER set this.** The README and `INTEGRATIONS.md` deployment checklists call this out.

## Persistence model

### MongoDB document design

`Project` is a flat document with auditing fields. Index strategy:

```
{ ownerId: 1, status: 1 }  — the most common query pattern
```

Auto-index creation is enabled via `auto-index-creation: true`. In production for high-traffic deployments, **disable this** and manage indexes via migrations — auto-creation can cause table-scan-while-creating-index incidents.

### Auditing

`@CreatedDate` and `@LastModifiedDate` are populated automatically (see `MongoAuditingConfig`). For a "who changed it" audit trail, also enable `@CreatedBy` / `@LastModifiedBy` and provide an `AuditorAware<String>` bean that returns the current JWT subject.

## Integration patterns

### The "Client" abstraction

Every shared service has:
1. An interface (e.g., `NotificationClient`) — what the domain code uses
2. An HTTP implementation (e.g., `HttpNotificationClient`) — used in production
3. A mock implementation (e.g., `MockNotificationClient`) — used when the URL is unset or `mock`

The selection happens in `@Configuration` based on env vars. Domain code never branches on "is the service up." This keeps tests clean and local dev frictionless.

### Resilience

Currently the HTTP clients use bare `RestClient` with default timeouts. For production, add:
- **Retry** with exponential backoff (Spring Retry or Resilience4j)
- **Circuit breaker** for the notification path so a dead Notification Service doesn't take down domain operations
- **Bulkheads** if you have multiple critical downstreams

For the AI Gateway, treat failures as non-fatal — return a graceful "AI features temporarily unavailable" rather than 500-ing the whole request.

## Observability

### Health
- `/actuator/health/liveness` — public, used by container orchestrator
- `/actuator/health/readiness` — public, includes Mongo connectivity
- `/actuator/health` — full details (requires ADMIN role in production)

### Metrics
- `/actuator/prometheus` — scraped by your platform Prometheus
- All metrics tagged with `application` and `client_id` so dashboards can filter per client

### Logs
- Structured logs encouraged; current config is plaintext. For production, add `logstash-logback-encoder` and ship JSON to your log aggregator (Loki, OpenSearch, Datadog).

### Tracing
- Not configured yet. Add `micrometer-tracing-bridge-otel` + `opentelemetry-exporter-otlp` for distributed tracing once you have a collector running. The shared services already accept the `traceparent` header.

## Performance notes

- Spring Boot's startup is ~3-4s on a modern machine for this template; for serverless / scale-to-zero needs, see Spring Native + GraalVM (not configured here).
- MongoDB queries are paginated; never expose unbounded list endpoints to clients.
- The `RestClient` instances are singletons (one per `@Bean` definition); they reuse connection pools.

## Failure modes & mitigations

| Failure | Effect | Mitigation |
|---|---|---|
| Keycloak down | New tokens can't be issued; existing valid tokens still work until expiry | Set generous JWT expiry (default here: 30 min) so a brief Keycloak outage isn't user-visible. Ensure Keycloak is HA in production. |
| MongoDB down | All persistence operations fail | Health check fails, container orchestrator can route traffic away. Have a managed Mongo with automated failover. |
| Notification Service down | Domain operations succeed but emails don't go out | Currently throws and propagates. **TODO**: queue notifications locally and retry, or fire-and-forget with logged failures. |
| AI Gateway down | AI features error out | Fall back gracefully (return a static helpful message) rather than 500. |
| Mongo write succeeds but notification fails | Inconsistent state — record exists but user wasn't notified | Hard to fully solve without an outbox pattern. Acceptable for low-stakes notifications; for critical ones (e.g., password reset), implement outbox + retry. |

## Future extensions

- **Outbox pattern** for guaranteed eventual delivery of notifications
- **Spring Modulith** to formalize module boundaries within the monolith
- **GraphQL** as an alternative to REST for clients that benefit (schema-first contract; saves round-trips)
- **WebSockets / SSE** for real-time UI (Spring already supports both)
- **Event sourcing** for audit-heavy domains (most clients won't need this; mention it for completeness)
