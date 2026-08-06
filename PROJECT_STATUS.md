# Project status

## Current repository state

Phases 1 through 7 are implementation-complete. ReconForge includes safe CSV
ingestion, restartable reconciliation jobs, immutable reconciliation results,
and an authenticated exception-review workflow. Review actions persist a
separate mutable `Resolution` aggregate, so a result's original classification
and matching explanation remain durable evidence.

## Current phase

Phase 7 - Result review and manual exception resolution is
implementation-complete. Runtime verification remains blocked by the local
Java and Docker prerequisites.

## Completed phases

- Phase 1 - Bootstrap, Flyway baseline, health, quality tooling, and CI
- Phase 2 - JWT identity, authorization, local users, and audit foundation
- Phase 3 - Secure import registration and local file staging
- Phase 4 - Restartable CSV import batch, transactions, and safe row errors
- Phase 5 - Versioned matching rules, immutable snapshots, and deterministic matching logic
- Phase 6 - Reconciliation Spring Batch orchestration and durable results
- Phase 7 - Result review, manual linking, resolution history, and concurrency control

## Pending phases

1. Complete runtime verification for Phases 1 through 7 after Java 21 and
   Docker Desktop are available
2. Phase 8 - Reporting, operational visibility, and API completion
3. Phase 9 - End-to-end hardening and portfolio delivery

## Phase 7 decisions

- `V8__resolutions.sql` adds one resolution per reconciliation result and an
  append-only `resolution_history` table. Resolution history records the actor,
  action, note, status, and resolution version; a PostgreSQL trigger prevents
  update or deletion.
- Original `ReconciliationResult` rows remain append-only. API responses expose
  both `originalClassification` and `currentStatus`; a completed resolution
  overlays `currentStatus: RESOLVED` without changing the original result.
- State transitions are deliberately small: no review -> `MANUALLY_LINKED`, no
  review -> `RESOLVED`, or `MANUALLY_LINKED` -> `RESOLVED`. Invalid, automatic
  matched, and already-resolved classifications cannot enter the review flow.
- Manual-link and resolve requests carry an explicit `expectedVersion`. A stale
  version produces `409 Conflict`. Resolution versioning, a unique result
  record, pessimistic lookup during mutation, and PostgreSQL partial unique
  indexes on manual internal/external transaction IDs prevent lost updates and
  duplicate manual links in a run.
- Manual links require the internal and external transaction to belong to the
  reconciliation job's selected import batches, have the expected source type,
  be normally imported (not a potential duplicate), and have the same currency.
- All result APIs require `ADMIN` or `ANALYST`. Detail responses show the
  selected transaction sides and the original matching explanation. Audit events
  record only IDs and job identifiers, never amounts, descriptions, notes, or
  other sensitive transaction data.

## Endpoints added

- `GET /api/reconciliation-results`
- `GET /api/reconciliation-results/{id}`
- `POST /api/reconciliation-results/{id}/manual-link`
- `POST /api/reconciliation-results/{id}/resolve`
- `GET /api/reconciliation-results/{id}/history`

The collection endpoint supports pageable searches filtered by reconciliation
job ID and original classification. Mutation request bodies require a nonblank
note of at most 1,000 characters and an `expectedVersion`.

## Tests added or extended

- Resolution domain state-transition tests.
- Review-service tests for invalid-result rejection, cross-currency rejection,
  stale expected-version conflicts, and manual-link history/audit behavior.
- PostgreSQL Testcontainers full-flow test for pagination, manual linking,
  resolving, immutable history, and audit events.
- Security Testcontainers/MockMvc coverage for unauthenticated and analyst
  result-review access.
- Flyway Testcontainers expectations now cover `V8`, `resolutions`, and
  `resolution_history` (seven application migrations, fourteen tables).

## Known limitations

- The machine exposes Java `1.8.0_271`; Maven Enforcer requires `[21,22)`, so
  compilation, Spotless, unit tests, Spring Batch tests, and Testcontainers
  cannot run locally.
- Docker Desktop's Linux engine is unavailable. PostgreSQL migration validation,
  duplicate manual-link race execution, two-user concurrent-resolution smoke
  testing, and paginated API smoke checks could not run.
- The manual resolution model is intentionally portfolio-scale: it does not add
  organizations, notification workflows, or external case-management systems.

## Verification status

- PRD, implementation plan, project status, and all existing Phase 1-6 code
  were reviewed before implementation.
- `git diff --check`: passed for tracked changes.
- `docker compose config --quiet`: passed.
- `mvnw.cmd clean verify`: executed with isolated workspace Maven caches and
  failed at Maven Enforcer because Java `1.8.0_271` is outside `[21,22)`.
- The PowerShell form of the requested `|`-separated targeted-test expression
  was parsed as a shell pipe. The equivalent Surefire command
  `-Dtest='*Resolution*,*Result*'` was executed and stopped at the same Java 21
  Enforcer gate before compilation or tests.
- `docker compose up -d db`: executed and failed because
  `dockerDesktopLinuxEngine` is unavailable.
- `docker compose down`: executed and failed for the same reason; no containers
  were started.

## Immediate next action

Install/select JDK 21 and start Docker Desktop's Linux engine. Run
`./mvnw clean verify`, `./mvnw test -Dtest='*Resolution*|*Result*'`, start
PostgreSQL, execute two concurrent analyst resolution requests against the same
result, attempt a duplicate manual-link race, verify one `409` for each race,
and smoke-test paginated result queries. Then implement Phase 8 - Reporting,
operational visibility, and API completion.
