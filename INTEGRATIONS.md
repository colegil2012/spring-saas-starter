# Integrations Guide — springboot-saas-starter

This document describes how this template interfaces with the **shared services tier**. Each integration has a clean interface and a mock fallback, so the app runs standalone for local dev and tests.

---

## Overview

```
┌──────────────────────────────────────────────────────────────┐
│  springboot-saas-starter (one deployable per client)         │
│                                                              │
│  ┌────────────┐  ┌────────────┐  ┌────────────┐              │
│  │ Web layer  │─▶│  Domain    │─▶│ MongoDB    │              │
│  │ (REST +    │  │  services  │  │            │              │
│  │  Thymeleaf)│  └─────┬──────┘  └────────────┘              │
│  └─────┬──────┘        │                                     │
│        │               ▼                                     │
│        │         ┌─────────────┐  ┌─────────────┐            │
│        │         │ Notification│  │ AI Gateway  │            │
│        │         │   Client    │  │   Client    │            │
│        │         └──────┬──────┘  └──────┬──────┘            │
│        │                │                │                   │
│        ▼                │                │                   │
│  ┌──────────┐           │                │                   │
│  │ Keycloak │           │                │                   │
│  │ (JWT     │           │                │                   │
│  │  validate)│          │                │                   │
│  └──────────┘           │                │                   │
└─────────────────────────┼────────────────┼───────────────────┘
                          ▼                ▼
                ┌──────────────────────────────┐
                │   Shared services tier       │
                │   (one instance, all clients)│
                └──────────────────────────────┘
```

---

## 1. Keycloak — Identity / Authorization

### Purpose
Every authenticated endpoint is protected by JWT validation. Tokens are issued by Keycloak (one realm per client deployment) and validated at request time against the realm's JWKS endpoint.

### Configuration

| Variable | Description | Example |
|---|---|---|
| `KEYCLOAK_ISSUER_URI` | Realm issuer. The app discovers the JWKS, end-session, etc. URLs from `/.well-known/openid-configuration`. | `https://auth.yourconsultancy.com/realms/acme-prod` |
| `KEYCLOAK_JWK_SET_URI` | Direct JWKS endpoint (faster startup than full discovery). | `https://auth.yourconsultancy.com/realms/acme-prod/protocol/openid-connect/certs` |
| `AUTH_DISABLED` | Dev-only bypass. **MUST be false in production.** | `false` |

### Role mapping

`SecurityConfig.jwtAuthenticationConverter()` maps Keycloak realm roles to Spring `ROLE_*` authorities:

```
realm role "ADMIN"  →  authority "ROLE_ADMIN"  →  @PreAuthorize("hasRole('ADMIN')")
```

Scopes (e.g., `openid`, `profile`) become `SCOPE_*` authorities.

### Per-client setup steps

1. In Keycloak, create a new realm for the client (e.g., `acme-prod`).
2. Create a client `<client-id>-app` with `redirectUris` and `webOrigins` set for the client's domains.
3. Define realm roles `USER` and `ADMIN` (and any client-specific roles).
4. Enable email verification, password policies, MFA per client requirements.
5. Set `KEYCLOAK_ISSUER_URI` and `KEYCLOAK_JWK_SET_URI` on the deployment.

### How the frontend gets a token

Two patterns supported:

- **SPA paired with this app** (e.g., a separate React frontend): use `keycloak-js` for browser PKCE flow.
- **Server-rendered Thymeleaf views in this app**: extend with `spring-boot-starter-oauth2-client` for cookie-based sessions. (Not included by default; this template is set up for API-first.)

---

## 2. Notification Service — Mail / SMS / Push

### Purpose
A single interface (`NotificationClient`) for all outbound communication. Domain code never calls JavaMailSender or Twilio directly — it tells the Notification Service "send template X to recipient Y with these variables."

### Why this matters operationally

- Mail backends (Mailcow, SES, Postmark) are swappable per environment without touching client code.
- Templates live in one catalog you maintain centrally.
- Bounce + complaint handling is centralized; per-client deliverability metrics aggregate naturally.
- Lets you bill clients accurately on volume.

### Configuration

| Variable | Description | Example |
|---|---|---|
| `NOTIFICATION_SERVICE_URL` | Base URL. Set to `mock` to log instead of send. | `https://notify.yourconsultancy.com` |
| `NOTIFICATION_SERVICE_KEY` | Bearer token, scoped to this client. | `cli_notify_live_...` |

### Code usage

```java
@Service
@RequiredArgsConstructor
class OrderService {
    private final NotificationClient notify;

    public void confirmOrder(Order order) {
        notify.send(NotificationRequest.email(
            order.getCustomerEmail(),
            "order_confirmation",
            Map.of("orderId", order.getId(), "total", order.getTotal())
        ));
    }
}
```

### Templates this template references

- `project_created` — confirmation when a user creates a project (sample)

When productizing for a client, register their templates in the Notification Service admin UI before deployment.

### Mock mode

When `app.notifications.base-url=mock` (or unset), `MockNotificationClient` is wired. It logs every send to stdout — useful for local dev and integration tests.

---

## 3. AI Gateway — LLM-powered features

### Purpose
The same logic as the Notification Service, applied to LLM calls. The app calls `aiGatewayClient.complete(...)` with a template ID and conversation; the gateway looks up the prompt + client context, calls the underlying provider, and returns a completion.

### Configuration

| Variable | Description | Example |
|---|---|---|
| `AI_GATEWAY_URL` | Base URL. `mock` for local. | `https://ai.yourconsultancy.com` |
| `AI_GATEWAY_KEY` | Bearer token. | `cli_ai_live_...` |

### Code usage

```java
var completion = aiGateway.complete(new AiCompletionRequest(
    "customer_support_assistant",
    List.of(new Message("user", question)),
    600,  // maxTokens
    Map.of("customerId", customer.getId())  // extra context the gateway can use
));

return completion.completion();
```

### Per-client setup

1. Register a prompt template in the AI Gateway admin UI.
2. Configure the model, temperature, system prompt, and any RAG corpus or fine-tune.
3. Issue a client-scoped API key.
4. Set `AI_GATEWAY_KEY` on the deployment.

---

## 4. MongoDB

### Purpose
Primary datastore. Choice of Mongo over Postgres is deliberate — flexible schema is well-suited to the kinds of business apps you'll be building (varied product/order/customer shapes per client). For workloads where strict schema or rich SQL helps, swap to `spring-boot-starter-data-jpa` + Postgres.

### Configuration

| Variable | Description |
|---|---|
| `MONGODB_URI` | Full connection string with credentials and replica set if applicable |

### Production options

- **MongoDB Atlas** — easiest, has a free tier for small clients
- **DigitalOcean Managed MongoDB** — good if you're already on DO
- **Self-hosted on the platform Kubernetes** — viable once you've got ops bandwidth

Whatever you choose, **automate backups and test restores monthly.**

---

## 5. Mailcow (indirect)

This template never talks to Mailcow directly. Mail flows through the Notification Service, which uses Mailcow as one possible relay backend. The Mailcow operations runbook is a separate document.

---

## 6. Object storage (S3-compatible)

### Purpose
File uploads (avatars, attachments, generated PDFs). Configured but not actively used in the sample code — drop in an S3 client (`software.amazon.awssdk:s3`) when needed.

### Configuration

| Variable | Description |
|---|---|
| `S3_ENDPOINT` | DO Spaces, MinIO, AWS, B2 endpoint URL |
| `S3_BUCKET` | Bucket name |
| `S3_ACCESS_KEY` / `S3_SECRET_KEY` | Credentials |
| `S3_PUBLIC_BASE` | Public URL prefix for served assets |

---

## Deployment checklist

Before going live for a new client:

- [ ] `CLIENT_ID` set
- [ ] Keycloak realm provisioned, env vars point at it
- [ ] `AUTH_DISABLED` is `false` (or unset)
- [ ] Notification Service registered the client + templates
- [ ] AI Gateway registered the client + templates (if used)
- [ ] MongoDB has automated backups
- [ ] Reverse proxy (Traefik/Caddy/nginx) in front of the app
- [ ] Prometheus scraping `/actuator/prometheus`
- [ ] End-to-end test: create user in Keycloak → log in → POST `/api/projects` → verify Notification Service receives the call → verify the email arrived
