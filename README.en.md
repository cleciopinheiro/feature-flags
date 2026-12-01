# feature-flags

[![CI](https://github.com/cleciopinheiro/feature-flags/actions/workflows/ci.yml/badge.svg)](https://github.com/cleciopinheiro/feature-flags/actions/workflows/ci.yml)
![Java](https://img.shields.io/badge/java-25-orange)
![Spring Boot](https://img.shields.io/badge/spring%20boot-4.2-6db33f)
![Angular](https://img.shields.io/badge/angular-22-dd0031)
![License: MIT](https://img.shields.io/badge/license-MIT-green)

A **feature flags service** built with **Spring Boot** and an **Angular** admin console: turn
features on and off per environment, release them to a percentage of users or to specific
audiences (targeting rules), with no redeploy, and with an audit trail of every change.

🇧🇷 [Leia em português](README.md)

![Flags per environment](docs/flags.jpg)

```bash
$ curl -X POST http://localhost:4200/api/v1/flags/new-checkout/evaluate \
    -H "X-API-Key: sdk-prd-…" -H "Content-Type: application/json" \
    -d '{"targetingKey": "user-42", "attributes": {"email": "ana@mybank.com.br"}}'

{"flagKey":"new-checkout","value":true,"reason":"TARGETING_MATCH","ruleIndex":0}
```

## Features

- **Flags per environment** (development, staging, production), each switched independently.
  Every new flag starts **off** everywhere.
- **Targeting rules**: `country IN [BR, PT]`, `email ENDS_WITH [@mybank.com.br]`,
  `appVersion STARTS_WITH [2.]`… Anyone matching any rule gets the feature.
- **Deterministic percentage rollouts** with MurmurHash3: a user always lands in the same bucket,
  raising the percentage only **adds** users, and each flag gets an independent cohort.
- **Every evaluation explains itself** (`DISABLED`, `TARGETING_MATCH`, `PERCENTAGE_ROLLOUT`…) and
  returns the user's bucket. An unknown flag is not an error: it returns `false` (safe default).
- **Audit trail**: who changed what, where, with the before and after state. The change and its
  audit entry are committed in the **same transaction**.
- **Optimistic locking**: two people editing the same flag cannot overwrite each other (HTTP 409).
- **Two security chains**: the admin console/API uses **JWT** with `ADMIN` / `VIEWER` roles; SDKs
  use a **per-environment key** (`X-API-Key`) that can be rotated.
- **Evaluation without database queries**: per-environment snapshots cached in Caffeine and
  cleared **after commit**.
- **Angular 22 console** (standalone components, signals, Angular Material): list with
  per-environment toggles, rules and rollout editor, a "what does user X get?" playground,
  paginated audit log and SDK key management.
- **OpenAPI/Swagger**, **RFC 9457 Problem Details** errors, Flyway, Actuator (health/readiness),
  Docker Compose and GitHub Actions CI.

| Rules and rollout editor | Playground |
| --- | --- |
| ![Editor](docs/flag-detail.jpg) | ![Playground](docs/playground.jpg) |

## Architecture

```mermaid
flowchart LR
    subgraph Clients
        UI["Angular console<br/>(JWT)"]
        APP["Your apps / SDKs<br/>(X-API-Key)"]
    end
    UI -->|/api/admin/**| ADM
    APP -->|/api/v1/**| SDK
    subgraph "Spring Boot"
        ADM[Admin API<br/>flags · environments · audit] --> SVC[FlagService]
        SVC -->|same transaction| AUD[AuditService]
        SVC -. "FlagsChangedEvent<br/>(after commit)" .-> CACHE
        SDK[SDK API] --> EVAL[EvaluationService]
        EVAL --> CACHE[("Caffeine cache<br/>snapshots per environment")]
        EVAL --> FE[FlagEvaluator<br/>rules + MurmurHash3]
    end
    SVC --> DB[("PostgreSQL<br/>Flyway · JSONB")]
    AUD --> DB
    CACHE -. "cache miss" .-> DB
```

How a flag is evaluated in an environment:

1. missing or archived flag → `false` (`FLAG_NOT_FOUND`)
2. off in the environment → `false` (`DISABLED`)
3. first matching targeting rule → `true` (`TARGETING_MATCH`)
4. rollout: 100% → `true`; otherwise `bucket(flagKey:targetingKey) < percentage` (`PERCENTAGE_ROLLOUT`)

## Getting started

Requirement: Docker.

```bash
git clone https://github.com/cleciopinheiro/feature-flags.git
cd feature-flags
docker compose up --build
```

| What | Where |
| --- | --- |
| Console | http://localhost:4200 (users `admin/admin` and `viewer/viewer`) |
| Swagger UI | http://localhost:4200/swagger-ui.html |
| Backend API | http://localhost:8080 |
| PostgreSQL | `localhost:5433` (featureflags/featureflags) |

Each environment's SDK key is shown under **Environments** in the console.

### Local development

```bash
docker compose up -d postgres          # database only
cd backend && ./mvnw spring-boot:run   # API on :8080 (Java 25)
cd frontend && npm install && npm start # console on :4200, proxying to the API
```

No local PostgreSQL? `./mvnw spring-boot:test-run` starts the API with a throwaway PostgreSQL via
Testcontainers.

## API

### For applications (`X-API-Key`)

| Method | Path | Description |
| --- | --- | --- |
| `POST` | `/api/v1/flags/{key}/evaluate` | Evaluate one flag for a context |
| `POST` | `/api/v1/evaluate` | Evaluate every active flag (to warm an SDK cache) |

The context follows [OpenFeature](https://openfeature.dev) naming:
`{"targetingKey": "user-42", "attributes": {"country": "BR", "plan": "premium"}}`.

### Administration (`Authorization: Bearer <jwt>`)

| Method | Path | Role |
| --- | --- | --- |
| `POST` | `/api/auth/login` | public |
| `GET` | `/api/admin/flags[?search=&includeArchived=]` | VIEWER |
| `POST` | `/api/admin/flags` | ADMIN |
| `PUT` | `/api/admin/flags/{key}` | ADMIN |
| `PUT` | `/api/admin/flags/{key}/environments/{env}` | ADMIN |
| `POST` | `/api/admin/flags/{key}/archive` · `/restore` | ADMIN |
| `GET` | `/api/admin/environments` | VIEWER (masked key) |
| `POST` | `/api/admin/environments/{env}/rotate-key` | ADMIN |
| `GET` | `/api/admin/audit[?flagKey=&page=&size=]` | VIEWER |
| `POST` | `/api/admin/playground/evaluate` | VIEWER |

Example: release the new checkout in production to employees plus 10% of everyone else:

```bash
curl -X PUT http://localhost:4200/api/admin/flags/new-checkout/environments/production \
  -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  -d '{
        "enabled": true,
        "rolloutPercentage": 10,
        "rules": [{"attribute": "email", "operator": "ENDS_WITH", "values": ["@mybank.com.br"]}],
        "version": 0
      }'
```

`version` is the version you read; if someone saved in between, the answer is `409 Conflict`.

## Design decisions

- **Evaluation is a pure function.** `FlagEvaluator` has no I/O and no Spring: it takes an
  immutable snapshot and a context and always returns the same answer. Easy to test, safe on the
  hot path.
- **MurmurHash3 implemented in the project**, checked against the reference vectors. Many feature
  flag tools use the same algorithm, so an SDK in another language would compute the same bucket.
- **The flag key is part of the hash**: otherwise the same 10% of users would get every
  experiment at once.
- **Cache cleared after commit** (`@TransactionalEventListener`). Clearing it inside the
  transaction would open a window where a concurrent request reloads the old data and caches it
  again. A short TTL bounds staleness across multiple instances.
- **Audit in the same transaction** (`Propagation.MANDATORY`): no change without a record, and no
  record of a change that never happened.
- **Rules stored as JSONB**: they are always read and written together with the configuration,
  so a separate table would only add joins.
- **Two independent `SecurityFilterChain`s**: a leaked SDK key gives no access to the admin API,
  and an admin JWT does not work as an SDK key.
- **Users from configuration** so the project runs on its own. In production, the extension
  point is Spring Security's OAuth2 resource server (Keycloak, Entra ID, Okta).
- **Safe by default**: new flags start off; missing or archived flags, and partial rollouts
  without a `targetingKey`, evaluate to `false`. A missing attribute never matches a rule, not
  even `NOT_IN`.

## Tests

```bash
cd backend && ./mvnw verify    # 39 tests: unit + integration against real PostgreSQL (Testcontainers)
cd frontend && npm test        # Vitest
```

- `FlagEvaluatorTest`: operators, evaluation order, rollout distribution (30% ± 1% over 100k
  users), stickiness, monotonicity and independence between flags.
- `MurmurHash3Test`: the algorithm's reference vectors.
- `FeatureFlagsApiIntegrationTest`: full lifecycle over HTTP (create → configure → evaluate →
  audit), version conflicts, roles, invalid keys, key rotation, Problem Details.

## Stack

Java 25 · Spring Boot 4.2 (Web MVC, Data JPA, Security, OAuth2 Resource Server, Validation,
Cache, Actuator) · Hibernate 7 · PostgreSQL 17 · Flyway · Caffeine · springdoc-openapi ·
JUnit 5 · Testcontainers · Angular 22 · Angular Material · RxJS · Vitest · Docker · GitHub Actions

## Roadmap

- Change streaming (SSE) so SDKs update without polling
- Java/TypeScript SDK with a local cache, OpenFeature-compatible
- Non-boolean variations (string, number, JSON) and A/B tests
- Segments shared between flags
- Four-eyes approval for production changes

## License

[MIT](LICENSE)
