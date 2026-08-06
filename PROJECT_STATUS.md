# Project status

## Current repository state

Phases 1 through 4 are implementation-complete. ReconForge is a Java 21 Spring
Boot modular monolith with PostgreSQL/Flyway persistence, JWT security,
append-only audit events, safe file staging, and a restartable Spring Batch CSV
import pipeline. Reconciliation, matching rules, exception review, and reports
are not yet implemented.

Phase 4 persists canonical transactions and safe per-row validation failures.
The `importCsvJob` opens the staged file through `FileStorage`, processes it in
chunks, and uses durable Spring Batch metadata plus source-row uniqueness to
resume without inserting committed rows again.

## Current phase

Phase 4 - Restartable CSV import batch is implementation-complete. Runtime
verification is blocked by the local Java and Docker prerequisites.

## Completed phases

- Pre-project repository inspection and PRD analysis
- Phase-based implementation plan and risk/assumption record
- Phase 1 - Bootstrap, configuration, Flyway baseline, health, and test scaffolding
- Phase 2 - Identity, JWT authorization, local user seeding, and audit foundation
- Phase 3 - Secure import registration, metadata persistence, and local file staging
- Phase 4 - Restartable CSV import batch, transactions, and row-error persistence

## Pending phases

1. Complete runtime verification for Phases 1 through 4 after Java 21 and Docker Desktop are available
2. Phase 5 - Matching rules and deterministic reconciliation engine
3. Phase 6 - Reconciliation job orchestration and durable results
4. Phase 7 - Result review and manual exception resolution
5. Phase 8 - Reporting, operational visibility, and API completion
6. Phase 9 - End-to-end hardening and portfolio delivery

## Phase 4 decisions

- `V5__transactions_and_import_errors.sql` creates `transactions`,
  `import_row_errors`, PostgreSQL Spring Batch metadata tables, and required
  sequences. Transaction amounts use `numeric(19,4)` and Java `BigDecimal`;
  no floating-point type is used.
- The canonical mapping validates required `externalTransactionId`,
  `transactionDate`, `amount`, `currency`, `description`, and `reference`.
  Dates use ISO-8601, money must not require rounding beyond four decimal
  places, and currencies must be recognised ISO-4217 codes. This intentionally
  resolves the prior ambiguous blank-ID assumption for the seeded canonical
  mappings; a later mapping version can relax it explicitly if needed.
- Valid records are normalized (trimmed values, uppercased currency, collapsed
  and uppercased matching reference) and receive a deterministic SHA-256
  fingerprint. In-batch duplicate fingerprints are retained as
  `POTENTIAL_DUPLICATE`; final duplicate reconciliation remains Phase 5 work.
- `POST /api/imports/{id}/start` accepts only `STAGED` batches;
  `POST /api/imports/{id}/restart` accepts only `FAILED` batches; completed
  batches cannot restart. State changes use a pessimistic database lock.
- Identifying job parameters are import batch ID, file checksum, and mapping
  version. A restart therefore creates a new execution of the same Spring Batch
  job instance. Storage key, charset, source type, and actor are explicitly
  non-identifying parameters.
- The reader stores its next committed data-row position in the Spring Batch
  execution context. The writer additionally protects `(import_batch_id,
  source_row_number)`, making replay of a committed row harmless. Invalid rows
  are recorded once with a safe code/message and source row number.
- Row validation exceptions are skipped; temporary writer failures retry up to
  three times. Any other writer failure marks the import `FAILED`; restart uses
  the saved reader checkpoint. `ImportWriteFailureInjector` is a no-op
  production test seam for retry/restart integration coverage.
- Batch start, restart, completion, and failure are audited without CSV cells,
  amounts, descriptions, or raw rows.

## Supported CSV fixtures and mappings

`canonical-internal` and `canonical-external`, both mapping version 1, require
the headers `externalTransactionId,transactionDate,amount,currency,description,reference`.
Synthetic internal/external fixtures with valid, invalid, and duplicate rows
are in `src/test/resources/fixtures/imports`. See `docs/IMPORT_CSV_FORMAT.md`
for the format and validation rules.

## Tests added or extended

- Unit tests for CSV reader checkpoint/restart behavior, normalization,
  `BigDecimal` precision, dates, currencies, references, and validation codes.
- PostgreSQL Testcontainers/MockMvc coverage for chunked success, skipped
  invalid rows, duplicate classification, progress/database counter agreement,
  temporary writer retry, forced failure, restart without duplicate writes, and
  authorization/state transitions.
- Flyway migration integration coverage now validates `V1`, `V2`, `V4`, and
  `V5` plus the transaction and row-error tables.

## Known risks and limitations

- The local environment has Java 8 only. Maven Enforcer correctly requires
  Java 21, so compilation and tests have not run.
- Docker Desktop's Linux engine is unavailable, preventing Compose, PostgreSQL,
  Testcontainers, Flyway migration, and manual import/restart checks.
- The endpoint uses the configured synchronous JobLauncher for deterministic
  portfolio behavior and testability. The durable Batch model supports an
  asynchronous launcher later without changing job identity or restart rules.
- CSV reader checkpointing assumes staged files are immutable, which Phase 3
  enforces through generated storage keys and immutable metadata.
- Only the canonical version-1 mappings exist. Arbitrary user-defined mapping
  expressions, cross-currency conversion, and final matching classification are
  intentionally deferred.

## Verification status

- PRD, implementation plan, prior status, and Phases 1 through 3 code: reviewed before implementation
- `git diff --check`: passed after Phase 4 changes
- `docker compose config --quiet`: passed
- `mvnw.cmd clean verify`: executed with an isolated workspace Maven cache;
  Maven Enforcer rejected detected Java `1.8.0_271` because this project
  requires `[21,22)`. Compilation and tests did not run.
- `mvnw.cmd test -Dtest='*Import*'`: executed with an isolated workspace Maven
  cache; stopped at the same Java 21 Enforcer gate before compiling or testing.
- `docker compose up -d db`: executed; failed because
  `dockerDesktopLinuxEngine` is unavailable.
- Manual import, forced failure/restart, and counter/SQL comparison could not
  run because the application and PostgreSQL cannot start.
- `docker compose down`: executed; failed for the same unavailable Docker
  Linux engine.

## Immediate next action

Install/select a Java 21 JDK and start Docker Desktop's Linux engine. Run
`mvnw.cmd clean verify`, `mvnw.cmd test -Dtest='*Import*'`, and
`docker compose up -d db`; perform a valid import, force/restart an import
failure, compare `/progress` counters with database counts, and run
`docker compose down`. Once verified, implement Phase 5 - Matching rules and
deterministic reconciliation engine.
