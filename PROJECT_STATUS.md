# Project status

## Current repository state

Phases 1 through 6 are implementation-complete. ReconForge now provides safe
CSV staging and ingestion, deterministic rule-snapshot matching, and durable,
restartable reconciliation runs. Each reconciliation run records its internal
and external import batches, immutable rule snapshot, lifecycle state,
checkpointed progress, classification statistics, and monetary-difference
total. Result rows are append-only at both the application and PostgreSQL
layers.

## Current phase

Phase 6 - Reconciliation job orchestration and durable results is
implementation-complete. Runtime verification is blocked by local Java and
Docker prerequisites.

## Completed phases

- Phase 1 - Bootstrap, Flyway baseline, health, quality tooling, and CI
- Phase 2 - JWT identity, authorization, local users, and audit foundation
- Phase 3 - Secure import registration and local file staging
- Phase 4 - Restartable CSV import batch, transactions, and safe row errors
- Phase 5 - Versioned matching rules, immutable snapshots, and deterministic matching logic
- Phase 6 - Reconciliation Spring Batch orchestration and durable results

## Pending phases

1. Complete runtime verification for Phases 1 through 6 after Java 21 and
   Docker Desktop are available
2. Phase 7 - Result review and manual exception resolution
3. Phase 8 - Reporting, operational visibility, and API completion
4. Phase 9 - End-to-end hardening and portfolio delivery

## Phase 6 decisions

- `V7__reconciliation_jobs_and_results.sql` adds reconciliation jobs and
  result rows, immutable rule-snapshot and import-batch references, progress
  and summary counters, one-to-one side constraints, active-pair protection,
  result replay keys, result lookup indexes, and an append-only PostgreSQL
  trigger for results.
- A run can start only from one `IMPORTED` internal batch and one `IMPORTED`
  external batch. Database and service constraints permit only one `PENDING`
  or `RUNNING` run for the pair; a contention conflict is reported as RFC 7807
  `409 Conflict`.
- Spring Batch identifies a run by its persisted reconciliation-job UUID. The
  reader rebuilds deterministic decisions from the saved matching-rule snapshot,
  checkpoints its decision index, and writes chunks transactionally. A stable
  SHA-256 result key plus job-side unique indexes prevents duplicate result rows
  after rollback or restart. Only failed runs can restart; completed runs cannot.
- Committed chunk write counts are durably reflected as `processedResults`.
  On successful completion, result rows are aggregated into all classification
  counters and a four-decimal monetary-difference total. Failed executions keep
  their completed rows and checkpoint for the same job-instance restart.
- Intentional later reruns require `allowRerun: true` on creation. The system
  creates a new immutable, incrementing `rerunNumber` for the same batch pair;
  callers must explicitly select a rule snapshot for that rerun. Existing run
  results are never rewritten.
- All start, restart, completion, failure, and launch-failure audit events use
  IDs, statuses, and non-sensitive counts only. Transaction amounts,
  descriptions, and result explanations are not audited.

## Endpoints added

- `POST /api/reconciliation-jobs`
- `GET /api/reconciliation-jobs`
- `GET /api/reconciliation-jobs/{id}`
- `POST /api/reconciliation-jobs/{id}/restart`

All four require authenticated `ADMIN` or `ANALYST` callers. The route is
default-deny for unauthenticated users and method security enforces the same
role boundary.

## Tests added or extended

- Domain tests for complete statistics, terminal-state restart rejection, and
  failed-run restart state transitions.
- Writer tests for replay-safe result persistence and the injectable temporary
  write-failure seam used by Spring Batch retry/rollback scenarios.
- Lifecycle tests for all result classifications, aggregate counters,
  four-decimal monetary totals, completion audit, and failed execution state.
- Service test for rejected incomplete import states.
- Existing security Testcontainers/MockMvc coverage now verifies that
  reconciliation jobs return RFC 7807 `401` when unauthenticated and are
  readable by an analyst.
- Flyway Testcontainers expectations now cover `V7`, the job/result tables,
  and six installed application migrations.

## Known limitations

- Java 21 is not installed locally; Maven sees Java `1.8.0_271`. Maven Enforcer
  therefore stops before compilation, Spotless, unit tests, Testcontainers, or
  Spring Batch tests can execute.
- Docker Desktop's Linux engine is unavailable, so PostgreSQL, Flyway against a
  live database, concurrent paired-run smoke tests, forced-failure/restart
  tests, and API-to-database statistic comparisons cannot run locally.
- Reconciliation is implemented as a portfolio-scale in-process Spring Batch
  job. It intentionally has no distributed scheduler, queue, microservice, or
  external bank integration.

## Verification status

- PRD, implementation plan, previous project status, and all Phase 1-5 source
  conventions were reviewed before implementation.
- `git diff --check`: passed for tracked changes.
- `docker compose config --quiet`: passed.
- `mvnw.cmd clean verify`: executed with isolated workspace Maven caches;
  Maven Enforcer failed because Java `1.8.0_271` is outside `[21,22)`. No
  compilation or tests ran.
- `mvnw.cmd test -Dtest='*Reconciliation*'`: executed and blocked at the same
  Java 21 Enforcer gate before compilation or tests.
- `docker compose up -d db`: executed and failed because
  `dockerDesktopLinuxEngine` is unavailable.
- `docker compose down`: executed and failed for the same unavailable Docker
  Linux engine. No containers were started.
- `spotless:apply`: attempted and could not load the Spotless plugin because it
  requires a newer Java runtime than Java 8.

## Immediate next action

Install/select JDK 21 and start Docker Desktop's Linux engine. Then run
`./mvnw clean verify`, `./mvnw test -Dtest='*Reconciliation*'`, start
PostgreSQL, launch the same internal/external fixture pair concurrently, force
one reconciliation write failure and restart it, and compare the API statistics
with persisted result rows. Then begin Phase 7 - Result review and manual
exception resolution.
