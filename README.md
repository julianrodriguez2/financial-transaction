# ReconForge

ReconForge is a portfolio-scale Java 21 financial transaction reconciliation engine. It handles synthetic CSV data only: secure staging, restartable imports, deterministic matching, durable review history, and safe CSV exports. It is intentionally one Spring Boot application with PostgreSQL—no real banking connections, queues, microservices, or Kubernetes.

## Architecture

```mermaid
flowchart LR
  Client[API client / Swagger UI] --> API[Spring Boot API]
  API --> Security[JWT security and audit]
  API --> Storage[Local file storage]
  Storage --> Import[Spring Batch import job]
  Import --> DB[(PostgreSQL + Flyway)]
  API --> Rules[Versioned matching rules]
  Rules --> Reconciliation[Spring Batch reconciliation job]
  Reconciliation --> DB
  API --> Review[Review, resolution, reporting]
  Review --> DB
```

The stack is Java 21, Spring Boot, Spring Security, Spring Batch, Flyway, PostgreSQL, Maven, Docker Compose, JUnit 5, Mockito, and Testcontainers. All timestamps are UTC; money is `BigDecimal` at four decimal places.

## Data model

```text
User --< user_roles
User --< ImportBatch --1 ImportedFile
ImportBatch --< Transaction
ImportBatch --< ImportRowError
MatchingRule --< MatchingRuleSnapshot
ReconciliationJob >-- internal ImportBatch
ReconciliationJob >-- external ImportBatch
ReconciliationJob >-- MatchingRuleSnapshot
ReconciliationJob --< ReconciliationResult --0..1 Resolution --< ResolutionHistory
User --< AuditEvent
```

Flyway owns both application tables and Spring Batch metadata. File contents remain in storage, never PostgreSQL. Audit events, rule snapshots, reconciliation results, and resolution history are append-only where practical.

## Clean-checkout setup

Prerequisites: JDK 21, Docker Desktop with its Linux engine running, and `curl`. The demo uses `jq` when available and otherwise falls back to Python 3. No local PostgreSQL is needed.

```bash
cp .env.example .env
docker compose up --build -d
docker compose ps
curl --fail http://localhost:8080/actuator/health
./mvnw clean verify
bash scripts/demo.sh
docker compose down -v
```

In Windows PowerShell use `Copy-Item .env.example .env` and `mvnw.cmd`. The `-v` teardown is only for this disposable local environment because it removes database and staged-file volumes. To run app code outside Compose, use `docker compose up -d db` then `./mvnw spring-boot:run -Dspring-boot.run.profiles=local`.

## Configuration and synthetic users

Copy `.env.example`; do not commit `.env`. Its values are local-only examples.

| Variable | Local Compose value | Production requirement |
| --- | --- | --- |
| `SPRING_PROFILES_ACTIVE` | `local` | `production` |
| `DATABASE_URL` | Compose database URL | Environment supplied |
| `DATABASE_USERNAME` | `reconforge` | Environment supplied |
| `DATABASE_PASSWORD` | local example | Required secret, environment only |
| `RECONFORGE_JWT_SECRET` | local example Base64 key | Required secret, environment only |
| `RECONFORGE_STORAGE_ROOT` | container storage volume | Writable safe storage path |

The production profile has no default database credentials or JWT secret. The image contains no secrets and runs as unprivileged user `reconforge`. Production requires a unique high-entropy Base64 signing key, managed credentials, TLS at ingress, and managed storage.

| Role | Email | Password source |
| --- | --- | --- |
| Administrator | `admin@reconforge.local` | `RECONFORGE_LOCAL_ADMIN_PASSWORD` |
| Analyst | `analyst@reconforge.local` | `RECONFORGE_LOCAL_ANALYST_PASSWORD` |

`examples/` contains fully synthetic records with no personal, customer, bank-account, payment-card, or real financial data.

## API walkthrough

```bash
curl -X POST http://localhost:8080/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"email":"analyst@reconforge.local","password":"ChangeMe123!"}'
```

Protected calls use `Authorization: Bearer <accessToken>`. The additive contract is API v1 and `/api` responses include `X-API-Version: v1`; send optional `X-Request-ID` for correlation. OpenAPI is at `/swagger-ui/index.html` and `/v3/api-docs`.

| Method | Endpoint | Access | Purpose |
| --- | --- | --- | --- |
| `POST` | `/api/auth/login` | Public | Issue short-lived JWT |
| `GET` | `/api/health`, `/actuator/health` | Public | Safe health probes |
| `GET` | `/actuator/info`, `/actuator/metrics/**` | Admin | Operations information |
| `GET` | `/api/audit-events` | Admin | Paginated audit trail |
| `POST`, `GET` | `/api/imports`, `/api/imports/{id}` | Admin, Analyst | Stage/list import metadata |
| `POST`, `GET` | `/api/imports/{id}/start`, `/restart`, `/progress` | Admin, Analyst | Operate imports |
| `GET`, `POST`, `PATCH` | `/api/matching-rules` | Admin | Manage rule versions and snapshots |
| `POST`, `GET` | `/api/reconciliation-jobs`, `/{id}`, `/{id}/restart` | Admin, Analyst | Operate reconciliation jobs |
| `GET`, `POST` | `/api/reconciliation-results`, `/{id}`, `/{id}/history`, `/{id}/manual-link`, `/{id}/resolve` | Admin, Analyst | Search and review exceptions |
| `GET` | `/api/reports/reconciliation/{id}/summary`, `/export` | Admin, Analyst | Reconciliation report |

Errors use RFC 7807 Problem Details with a stable code and request ID.

### CSV format and demonstration

The `canonical-internal` and `canonical-external` mappings require UTF-8 CSV headers:

```text
externalTransactionId,transactionDate,amount,currency,description,reference
```

Dates are `YYYY-MM-DD`; currencies are uppercase three-letter ISO codes; money is a decimal stored at four decimal places. Uploads reject unsafe paths/extensions, stream a SHA-256 checksum, enforce byte/row limits, and deduplicate identical content per source type. A duplicate is `409` with the existing import ID, which clients should retrieve instead of re-uploading.

`bash scripts/demo.sh` performs the complete API-only flow against a fresh local database: seeded-user login; internal/external uploads; both imports; admin rule and returned snapshot; reconciliation; exception manual-link and resolution; summary/export; and audit verification. It loads local credentials from `.env`, uses `examples/internal-demo.csv` and `examples/external-demo.csv`, then writes `reconciliation-demo.csv`.

For Git Bash, install `jq` with `pacman -S mingw-w64-x86_64-jq` if Python 3 is not available. Start from a fresh disposable demo database (`docker compose down -v` followed by `docker compose up --build -d`) before rerunning the whole script; the application intentionally prevents duplicate uploads and duplicate reconciliation runs.

## Security and operations

- BCrypt passwords, signed time-limited JWTs, default-deny authorization, explicit CORS, and no credential/token audit logging.
- The image initializes ownership of its mounted local storage directory at startup, then starts Java as the unprivileged `reconforge` user.
- Public surfaces are login, safe health, and OpenAPI only; audit and actuator info/metrics are admin-only.
- Batch parameters include checksum/mapping version. Constraints, job metadata, optimistic locking, and result keys provide replay safety and restartability.
- Exports quote RFC 4180 cells and prefix `=`, `+`, `-`, and `@` cells to prevent spreadsheet formula injection.
- Compose checks PostgreSQL with `pg_isready`, waits for it before app startup, and checks the application at `/actuator/health`.

## Verification and CI

`./mvnw clean verify` runs formatting, compile, unit tests, PostgreSQL Testcontainers integration tests, package, and JaCoCo. For fast feedback without Testcontainers use:

```bash
./mvnw clean verify -Pfast
```

GitHub Actions runs fast verification, then full Testcontainers verification and a Docker build. Pull requests use dependency review. An optional OWASP Dependency-Check report is available with `./mvnw verify -Psecurity-scan`; review findings before release.

## Known limitations

- This local portfolio project is not a regulated banking system: no SSO, multi-tenancy, key rotation, antivirus scanning, object-store implementation, or external fraud/compliance integration.
- CSV exports are synchronous streams rather than queued, retained artifacts.
- Backups, TLS, secrets management, monitoring retention, and deployment policy are manual production responsibilities.
