# springboot-saas-starter

**The workhorse template for custom business applications.** Spring Boot 3.4 / Java 21, MongoDB, Keycloak-ready, integrated with the shared services tier.

This template is the foundation for most custom apps you'll build — anywhere a client needs a real backend with auth, persistence, and business logic. Pair with `marketing-site-starter` for the public-facing site, or use the included Thymeleaf landing if a single-deployable footprint is preferred.

---

## What's in the box

| Layer | Tech | Notes |
|---|---|---|
| Runtime | Spring Boot 3.4.1 / Java 21 | LTS-aligned |
| Web | Spring MVC + Thymeleaf | htmx-friendly for low-JS interactivity |
| Persistence | Spring Data MongoDB | `@CreatedDate` / `@LastModifiedDate` auditing enabled |
| Security | OAuth2 Resource Server + Keycloak | Realm role mapping included; dev-mode bypass via `AUTH_DISABLED=true` |
| Validation | Jakarta Bean Validation | DTOs and entities |
| Observability | Actuator + Micrometer + Prometheus | Tagged with `client_id` |
| Testing | JUnit 5 + Testcontainers + spring-security-test | Real Mongo in tests, forged JWTs |
| Container | Multi-stage Dockerfile | Maven build → JRE 21 alpine, non-root |
| CI | GitHub Actions | type-check + tests + Docker build |

Sample features included:
- `Project` domain entity with full CRUD REST endpoints (`/api/projects`)
- Notification Service integration on project creation (sends email)
- Mock implementations of all shared services so the app runs standalone

---

## Quick start

### Local dev with everything in Docker

```bash
cp .env.example .env
docker compose up --build
```

This brings up:
- The app at <http://localhost:8080>
- MongoDB at `localhost:27017`
- Keycloak at <http://localhost:8081> (admin / admin)

The dev Keycloak realm `saas-starter-dev` is auto-imported with two test users:
- `demo` / `demo` — has role `USER`
- `admin` / `admin` — has roles `USER` + `ADMIN`

### Local dev without Docker (fastest iteration)

You'll need a Mongo running somewhere. Easiest: `docker run -d -p 27017:27017 mongo:7`.

```bash
# Skip Keycloak entirely:
AUTH_DISABLED=true mvn spring-boot:run
```

Visit <http://localhost:8080> for the landing page; <http://localhost:8080/api/projects> for the (unauthenticated, dev-only) API.

### Hitting the API with a real JWT

After `docker compose up`, get a token from Keycloak:

```bash
curl -X POST http://localhost:8081/realms/saas-starter-dev/protocol/openid-connect/token \
  -d "grant_type=password" \
  -d "client_id=saas-starter-app" \
  -d "username=demo" \
  -d "password=demo" \
  | jq -r .access_token
```

Use the token:

```bash
TOKEN="paste-token-here"
curl -X POST http://localhost:8080/api/projects \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"title":"My first project","description":"Test."}'
```

---

## Project layout

```
src/main/java/com/yourconsultancy/template/saas/
├── SaasStarterApplication.java       # Entry point
├── config/
│   ├── AppProperties.java            # Typed config binding
│   ├── ConfigurationPropertiesConfig.java
│   ├── MongoAuditingConfig.java      # @CreatedDate enabling
│   └── SecurityConfig.java           # JWT + dev bypass
├── domain/
│   ├── Project.java                  # Sample entity
│   └── ProjectRepository.java
├── integration/
│   ├── notifications/                # Notification Service client
│   │   ├── NotificationClient.java   # Interface
│   │   ├── HttpNotificationClient.java
│   │   └── MockNotificationClient.java
│   └── ai/
│       └── AiGatewayClient.java      # AI Gateway client (interface + impls)
└── web/
    ├── LandingController.java        # Renders Thymeleaf landing
    └── ProjectController.java        # Sample REST controller

src/main/resources/
├── application.yml
├── static/css/landing.css
└── templates/index.html              # Thymeleaf landing

infra/keycloak/
└── saas-starter-dev-realm.json       # Auto-imported on first boot
```

---

## Customizing for a new client

1. Update `pom.xml` — `<artifactId>`, `<groupId>`, `<name>`.
2. Rename root package `com.yourconsultancy.template.saas` to your client's namespace.
3. Replace the sample `Project` domain with your client's actual domain entities.
4. Edit `application.yml` defaults if needed (most should come from env vars).
5. Replace the Thymeleaf landing copy and CSS tokens.
6. Update `infra/keycloak/saas-starter-dev-realm.json` with the realm name you'll use in production.
7. Set production env vars per [INTEGRATIONS.md](./INTEGRATIONS.md).

---

## Architecture & integrations

- [ARCHITECTURE.md](./ARCHITECTURE.md) — component map, request flows, boundary decisions
- [INTEGRATIONS.md](./INTEGRATIONS.md) — wiring to Keycloak, Notification Service, AI Gateway, S3-compatible storage, Mailcow

---

## Testing

```bash
mvn verify
```

This runs the integration test (`ProjectControllerIT`) against a real MongoDB via Testcontainers. JWTs are forged in-process via `spring-security-test`'s post-processor — no Keycloak needed for tests.

---

## Production checklist

- [ ] `CLIENT_ID` set per deployment
- [ ] `MONGODB_URI` points at a managed Mongo (Atlas, DO Managed, etc.) with backups
- [ ] `KEYCLOAK_ISSUER_URI` points at production Keycloak realm
- [ ] `AUTH_DISABLED` is **not** set (or is explicitly `false`)
- [ ] Real `NOTIFICATION_SERVICE_URL` and key configured
- [ ] Real `AI_GATEWAY_URL` and key configured (if app uses AI features)
- [ ] Reverse proxy (Traefik, Caddy, nginx) terminating TLS in front of the app
- [ ] `forward-headers-strategy: framework` (already set) so X-Forwarded-* are respected
- [ ] Prometheus scraping `/actuator/prometheus`
- [ ] Mongo backups verified by restoring to a sandbox

---

## License

Internal use by [Your Consultancy] and licensed clients. See LICENSE.
