# Project status

## Current repository state

All nine planned phases are implementation-complete. ReconForge is a Java 21,
single-process Spring Boot application with PostgreSQL/Flyway persistence,
JWT roles, append-only auditing, secure CSV staging, restartable Spring Batch
imports and reconciliation, review/resolution history, and formula-safe CSV
reporting. Phase 9 adds a non-root container image, full local Compose stack,
container health checks, split CI verification, an end-to-end Testcontainers
workflow, synthetic fixtures, and delivery documentation.

## Current phase

Phase 9 - End-to-end hardening and portfolio delivery: implementation complete;
final verification is in progress.

## Completed phases

- Phase 1 - Bootstrap, Flyway baseline, health, quality tooling, and CI
- Phase 2 - JWT identity, authorization, local users, and audit foundation
- Phase 3 - Secure import registration and local file staging
- Phase 4 - Restartable CSV import batch, transactions, and safe row errors
- Phase 5 - Versioned matching rules, immutable snapshots, and deterministic matching
- Phase 6 - Reconciliation orchestration, concurrency controls, and durable results
- Phase 7 - Result review, manual linking, resolution history, and optimistic concurrency
- Phase 8 - Reporting, operational visibility, OpenAPI, and API conventions
- Phase 9 - Docker/Compose delivery, CI split, synthetic E2E coverage, and portfolio documentation

## Pending phases

No implementation phases remain. Runtime verification and any real deployment
are pending local prerequisites.

## Phase 9 decisions

- `Dockerfile` uses a Java 21 multi-stage build and a Java 21 Alpine JRE runtime.
  The runtime application executes as non-root user `reconforge`; no secret is
  copied into the image.
- Compose provides a disposable local application, PostgreSQL, named database
  and storage volumes, `pg_isready` database health, dependency health ordering,
  and an application `/actuator/health` probe. The Compose defaults are only
  for local demonstration.
- The production profile continues to require database credentials and
  `RECONFORGE_JWT_SECRET` from environment variables. `.env.example` is a
  clearly marked local sample, not deployment configuration.
- Maven now runs unit tests with Surefire and `*IntegrationTest` classes with
  Failsafe. `-Pfast` skips Testcontainers integration tests; regular
  `clean verify` remains the full suite. CI runs both, then builds the image.
- Dependency review runs on pull requests; an optional scheduled/manual OWASP
  Dependency-Check job publishes its report and fails at CVSS 9+. No scan
  result is claimed until it has run in a Java 21/network-enabled environment.
- Matching-rule create/revise responses now include `matchingRuleSnapshotId`.
  This closes the API-only workflow gap: reconciliation creation requires the
  immutable snapshot ID.
- `V9__align_fixed_length_string_columns.sql` converts PostgreSQL `CHAR`
  checksum, fingerprint, result-key, and currency columns to `VARCHAR`.
  Existing validation constraints preserve the same fixed-length/format rules,
  while the types now match Hibernate's Java `String` mapping.
- The end-to-end Testcontainers test uses only seeded synthetic users and the
  synthetic CSV fixtures. It logs in, imports both sides, creates a rule,
  reconciles, manually links/resolves an exception, exports CSV, and verifies
  audit event types.

## Tests and regression coverage

- New `EndToEndWorkflowIntegrationTest` covers seeded login, uploads, import
  completion, reconciliation, resolution, report export, and audit retrieval
  against PostgreSQL Testcontainers.
- Existing focused suites cover failed-job restart, duplicate checksum uploads,
  import idempotency/replay constraints, concurrent reconciliation launch,
  authorization, empty-database Flyway migrations, row validation, matching,
  review conflicts, report escaping, and startup/OpenAPI behavior.
- The Failsafe split makes those PostgreSQL/Testcontainers tests part of full
  verification while leaving fast local feedback available without Docker.

## Synthetic local credentials

The local profile seeds `admin@reconforge.local` and
`analyst@reconforge.local`. Their passwords are provided only by
`RECONFORGE_LOCAL_ADMIN_PASSWORD` and `RECONFORGE_LOCAL_ANALYST_PASSWORD`.
The copied `.env.example` default is `ChangeMe123!` for local demonstration.
Do not use either sample credential or JWT key outside disposable local use.

## Verification status

- PRD, implementation plan, project status, and the Phase 1-8 repository
  modules/tests were reviewed before Phase 9 changes.
- `git diff --check`: passed after the final Phase 9 edits. Spotless also
  passes with Java 21 selected.
- `docker compose config --quiet`: passed with the safe local environment
  variables supplied for interpolation.
- Docker Desktop 4.59 / Engine 29.2.0 is available. Compose built the image,
  started PostgreSQL and the application, and `/actuator/health` returned
  `{"status":"UP"}`. The application runs as unprivileged `reconforge`, and
  its mounted storage directory is writable by that user.
- Docker Engine 29 requires Docker API 1.44+. Testcontainers 1.20.6 otherwise
  negotiated an unsupported API version, so `src/test/resources/docker-java.properties`
  pins the test-only Docker API version to 1.44. A focused PostgreSQL
  Testcontainers Flyway run then connected successfully and migrated an empty
  database through all eight migrations to V9.
- The first full `mvnw.cmd clean verify` after enabling Testcontainers ran all
  39 unit tests and 26 integration tests. It exposed stale verification
  expectations/async test handling and a method-security 403 mapping issue.
  Those defects were corrected: Flyway now expects eight migrations, method
  security produces RFC 7807 403 responses, and streaming CSV tests await the
  async dispatch without reauthorizing it.
- The focused Testcontainers regression run for
  `EndToEndWorkflowIntegrationTest` and
  `ReconciliationReportIntegrationTest` passed: 39 unit tests plus both
  end-to-end/export integrations, covering login, upload, import,
  reconciliation, resolution, CSV export, and export audit events.
- A final clean all-tests Maven run and a clean-volume Compose/demo run remain
  pending execution approval. They must not be reported as passed until run.
- No security scan finding is available for review yet. The scan is configured
  but unexecuted; no clean scan is claimed.

## Known limitations and remaining manual deployment steps

- The only outstanding verification is the final clean full suite and clean
  Compose demo rerun. Docker Desktop is available and the focused PostgreSQL,
  end-to-end, and export checks pass.
- The container build needs registry access for its Java/Maven base images and
  Maven dependencies.
- Before a deployment, provide production-only environment secrets, provision
  PostgreSQL and persistent storage/backups, configure TLS/ingress and monitor
  retention, run the full suite/security scan, and replace local seed users.

## Immediate next action

Run the remaining final verification with Docker Desktop available:

```bash
$env:DOCKER_HOST = 'npipe:////./pipe/dockerDesktopLinuxEngine'
.\mvnw.cmd clean verify
docker compose down -v
docker compose up --build -d
bash scripts/demo.sh
docker compose down -v
```

Review the optional `./mvnw verify -Psecurity-scan` report and resolve or
formally document any findings before making an image available outside local use.
