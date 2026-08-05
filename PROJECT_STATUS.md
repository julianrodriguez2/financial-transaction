# Project status

## Current repository state

Phase 1 foundation is implemented. The repository now contains a Java 21 Spring
Boot Maven application, Maven Wrapper, PostgreSQL-only Docker Compose file,
Flyway baseline migration, GitHub Actions workflow, quality plugins, package
skeleton, typed configuration, health endpoint, and Phase 1 tests. No business
entities, import/reconciliation logic, business APIs, or batch jobs have been
created.

## Current phase

Phase 1 - Bootstrap and runnable local foundation is implementation-complete,
but its runtime verification is blocked by missing local prerequisites.

## Completed phases

- Pre-project repository inspection
- PRD analysis
- Phase-based implementation plan and risk/assumption record
- Phase 1 project scaffold and configuration
- Phase 1 Flyway baseline migration
- Phase 1 health and Problem Details implementation
- Phase 1 test and CI scaffolding

## Pending phases

1. Complete Phase 1 runtime verification after Java 21 and Docker Desktop are available
2. Phase 2 - Identity, authorization, and audit foundation
3. Phase 3 - Import registration and secure file staging
4. Phase 4 - Restartable CSV import batch
5. Phase 5 - Matching rules and deterministic reconciliation engine
6. Phase 6 - Reconciliation job orchestration and durable results
7. Phase 7 - Result review and manual exception resolution
8. Phase 8 - Reporting, operational visibility, and API completion
9. Phase 9 - End-to-end hardening and portfolio delivery

## Known risks

- The PRD does not specify sample CSV layouts, mapping semantics, tolerance
  defaults, score thresholds, or a supported-currency policy.
- File checksum scope and intentional re-import behavior follow the documented
  plan assumption until product requirements change.
- Correctness depends on PostgreSQL transaction behavior, unique constraints,
  and Spring Batch restart tests; these must use Testcontainers rather than H2.
- Financial rounding/scale policy must be agreed and encoded before imports are
  accepted.
- The local environment has Java 8 only; Maven Enforcer intentionally requires
  Java 21, so the full Maven build cannot run until a JDK 21 is installed.
- Docker Desktop is installed but its Linux engine is not running. The request
  to start it was declined, so PostgreSQL Compose and Testcontainers tests could
  not run.

## Verification status

- Repository inventory and required document review: passed
- Docker Compose configuration: passed (`docker compose config`)
- `docker compose up -d db`: blocked; Docker Desktop Linux engine pipe was unavailable
- `docker compose down`: blocked for the same unavailable Docker Desktop Linux engine
- Maven Wrapper download/version check: passed with Maven 3.9.9 using a workspace-local cache
- `mvnw.cmd clean verify`: reached Maven Enforcer and failed as expected because
  the detected runtime is Java 8 (`1.8.0_271`), outside the required `[21,22)` range
- Flyway Testcontainers migration test: not run; Docker engine unavailable
- Application-context, health, and Problem Details tests: not run; Docker engine unavailable

## Immediate next action

Install or make a Java 21 JDK available, start Docker Desktop's Linux engine,
then run `docker compose up -d db`, `mvnw.cmd clean verify` (or `./mvnw clean
verify` on Unix), and `docker compose down`. Once those pass, begin Phase 2 -
Identity, authorization, and audit foundation.
