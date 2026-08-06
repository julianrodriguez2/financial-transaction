# Project status

## Current repository state

Phases 1 through 8 are implementation-complete. ReconForge now includes
authenticated reporting calculated directly from durable reconciliation rows,
formula-safe RFC 4180 CSV export, audit coverage, OpenAPI bearer metadata,
correlation/error conventions, and secure operational endpoints. No reporting
table or `V9` migration was added because report state is derived safely from
existing immutable results and resolution overlays.

## Current phase

Phase 8 - Reporting, operational visibility, and API completion is
implementation-complete. Runtime verification remains blocked by local Java
and Docker prerequisites.

## Completed phases

- Phase 1 - Bootstrap, Flyway baseline, health, quality tooling, and CI
- Phase 2 - JWT identity, authorization, local users, and audit foundation
- Phase 3 - Secure import registration and local file staging
- Phase 4 - Restartable CSV import batch, transactions, and safe row errors
- Phase 5 - Versioned matching rules, immutable snapshots, and deterministic matching logic
- Phase 6 - Reconciliation Spring Batch orchestration and durable results
- Phase 7 - Result review, manual linking, resolution history, and concurrency control
- Phase 8 - Reporting, operational visibility, OpenAPI, and API conventions

## Pending phases

1. Complete runtime verification for Phases 1 through 8 after Java 21 and
   Docker Desktop are available
2. Phase 9 - End-to-end hardening and portfolio delivery

## Phase 8 decisions

- Summary and CSV export are calculated directly from persisted result rows and
  resolution overlays. This avoids speculative export metadata and therefore no
  `V9__reporting_support.sql` is necessary.
- A resolved review contributes `RESOLVED` as the report's current status while
  retaining the immutable original classification. Summary totals are current
  status totals. Match percentage is exact automatic `MATCHED` results divided
  by all results; probable and resolved outcomes remain explicit counters.
- Exports are scoped to a single reconciliation job, page through immutable
  results in stable creation/UUID order, and write 20 always-quoted RFC 4180
  columns. Cells beginning with `=`, `+`, `-`, or `@` receive a leading
  apostrophe before quoting to prevent spreadsheet formula execution.
- Each export request writes a safe audit event with only the reconciliation job
  ID and `CSV` format. It never records amounts, descriptions, CSV cells, or
  output data.
- `X-API-Version: v1` marks the current additive `/api` contract. Breaking
  changes will use a new URL version. Problem Details now carry stable generic
  error codes and the existing correlation/request ID. Specific upload codes
  remain more precise where already defined.
- Public health remains limited to `/api/health` and `/actuator/health`.
  `/actuator/info` and `/actuator/metrics` require `ADMIN`. Metrics include
  safe running/failed reconciliation-job gauges, and reconciliation batch
  completion emits structured ID/status-only log data.

## Endpoints added

- `GET /api/reports/reconciliation/{jobId}/summary`
- `GET /api/reports/reconciliation/{jobId}/export`

Both require `ADMIN` or `ANALYST`. OpenAPI is available through
`/swagger-ui/index.html` and `/v3/api-docs`; the documentation now advertises
JWT bearer authentication and API v1 metadata.

## Tests added or extended

- Unit tests for summary totals, monetary-difference aggregation, and match
  percentage.
- Unit tests for RFC 4180 quoting and all formula-injection prefixes.
- PostgreSQL Testcontainers report-flow test for summary totals, CSV headers,
  formula escaping, and export audit events.
- Authorization coverage for anonymous report access and analyst report access.
- OpenAPI configuration test for version and bearer scheme.
- Existing application-context/health coverage remains the startup smoke suite.

## Documentation

`README.md` now covers Java/Docker setup, seeded users, JWT authentication,
API/correlation version conventions, canonical CSV headers and validation,
report use, operational endpoints, and the complete synthetic workflow.

## Known limitations

- Java `1.8.0_271` is the only available runtime. Maven Enforcer requires Java
  `[21,22)`, blocking compilation, Spotless, JUnit, Testcontainers, and Spring
  Boot startup.
- Docker Desktop's Linux engine is unavailable. PostgreSQL migration validation,
  report endpoint integration execution, CSV column/escaping smoke validation,
  batch metrics inspection, and export permission checks could not run.
- CSV export is synchronous and bounded/page-streamed for this portfolio
  release. It intentionally has no asynchronous export queue or stored export
  artifacts.

## Verification status

- PRD, implementation plan, project status, and Phase 1-7 code were reviewed
  before implementation.
- `git diff --check`: passed for tracked changes.
- `docker compose config --quiet`: passed.
- `mvnw.cmd clean verify`: executed with isolated workspace Maven caches and
  failed at Maven Enforcer because Java `1.8.0_271` is outside `[21,22)`.
- The Windows-safe Surefire equivalent of the requested targeted command,
  `-Dtest='*Report*,*OpenApi*'`, was executed and stopped at the same Java 21
  Enforcer gate before compilation or tests.
- `docker compose up -d db`: executed and failed because
  `dockerDesktopLinuxEngine` is unavailable.
- `mvnw.cmd spring-boot:run -Dspring-boot.run.profiles=local`: executed and
  stopped at the Java 21 Enforcer gate, so a live export smoke test could not
  start.
- `docker compose down`: executed and failed for the same unavailable Docker
  Linux engine; no containers were started.

## Immediate next action

Install/select JDK 21 and start Docker Desktop's Linux engine. Run
`./mvnw clean verify` and `./mvnw test -Dtest='*Report*|*OpenApi*'`, start the
application with the local profile, create a synthetic completed reconciliation
run, export it, validate all 20 CSV columns and formula escaping, compare the
summary to persisted rows, inspect protected metrics as an admin, then begin
Phase 9 - End-to-end hardening and portfolio delivery.
