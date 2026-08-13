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
runtime verification is environment-blocked.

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
- `docker compose up --build -d`: executed and failed before a build/start.
  Docker Desktop's `dockerDesktopLinuxEngine` named pipe is unavailable.
- On 2026-08-10, after Java 21 was selected, `mvnw.cmd compile` passed after
  correcting the Jackson customizer import. The Docker-free
  `mvnw.cmd clean verify -Pfast` then passed formatting, compilation, 39 unit
  tests, packaging, and JaCoCo.
- A Docker-enabled `mvnw.cmd clean verify` was attempted. It compiled and
  packaged successfully, but all nine Testcontainers integration tests failed
  because no Docker daemon was reachable; no application-level integration
  assertion failed.
- `docker compose up --build -d` subsequently built the container successfully,
  applied Flyway V9 to the local PostgreSQL volume, and the live
  `/actuator/health` endpoint returned `{"status":"UP"}`.
- The health wait and documented end-to-end demo could not run because the
  application never started. `docker compose down -v` was nevertheless
  attempted and failed against the same unavailable Docker engine; no local
  Compose volumes were created or removed.
- No security scan finding is available for review yet. The scan is configured
  but unexecuted; no clean scan is claimed.

## Known limitations and remaining manual deployment steps

- Java 21 is now selected and compilation passes. Docker Desktop's Linux engine
  is still unavailable, blocking Testcontainers and Compose release checks.
- The container build needs registry access for its Java/Maven base images and
  Maven dependencies. It is intentionally not tested without a Docker engine.
- Before a deployment, provide production-only environment secrets, provision
  PostgreSQL and persistent storage/backups, configure TLS/ingress and monitor
  retention, run the full suite/security scan, and replace local seed users.

## Immediate next action

With Docker's Linux engine available, run:

```bash
cp .env.example .env
docker compose up --build -d
./mvnw clean verify
bash scripts/demo.sh
docker compose down -v
```

Review the optional `./mvnw verify -Psecurity-scan` report and resolve or
formally document any findings before making an image available outside local use.
