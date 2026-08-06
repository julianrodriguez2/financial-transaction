# Project status

## Current repository state

Phases 1 through 3 are implementation-complete. ReconForge is a Java 21 Spring
Boot modular monolith with PostgreSQL/Flyway persistence, JWT security,
append-only audit logging, and secure CSV import registration/staging. The
repository does not yet contain transaction-row parsing, Spring Batch import
jobs, reconciliation logic, matching rules, or reporting.

Phase 3 adds `storage` and `importing` modules. A CSV is streamed to an
isolated local staging directory, SHA-256 hashed, preflight checked, registered
transactionally, and moved to a generated storage key. PostgreSQL stores only
metadata; it never stores file bytes.

## Current phase

Phase 3 - Import registration and secure file staging is implementation-
complete. Runtime verification remains blocked by missing local prerequisites.

## Completed phases

- Pre-project repository inspection and PRD analysis
- Phase-based implementation plan and risk/assumption record
- Phase 1 - Bootstrap, configuration, Flyway baseline, health, and test scaffolding
- Phase 2 - Identity, JWT authorization, local user seeding, and audit foundation
- Phase 3 - Secure import registration, metadata persistence, and local file staging

## Pending phases

1. Complete runtime verification for Phases 1 through 3 after Java 21 and Docker Desktop are available
2. Phase 4 - Restartable CSV import batch
3. Phase 5 - Matching rules and deterministic reconciliation engine
4. Phase 6 - Reconciliation job orchestration and durable results
5. Phase 7 - Result review and manual exception resolution
6. Phase 8 - Reporting, operational visibility, and API completion
7. Phase 9 - End-to-end hardening and portfolio delivery

## Phase 3 decisions

- Uploads are accepted only from authenticated `ADMIN` or `ANALYST` users;
  route security and method security both enforce this.
- `import_batches`, `imported_files`, and versioned `column_mappings` are in
  `V4__imports_and_files.sql`. Mutable import/file aggregates use optimistic
  locking. The migration intentionally follows V2 directly because JWT uses no
  persistence migration.
- Phase 3 seeds the named canonical mappings `canonical-internal` and
  `canonical-external`, version 1. Both require the headers
  `externalTransactionId, transactionDate, amount, currency, description,`
  and `reference`. This is only structural preflight; transaction parsing and
  field validation begin in Phase 4.
- A checksum plus source type is the idempotency key. The first valid upload
  returns `201 Created`; a repeat of the same bytes for the same source type
  returns `409 Conflict` with the existing import ID, source type, and
  checksum. The database unique constraint decides concurrent races. Identical
  content is permitted once for each source type.
- The local adapter permits only generated `imports/<UUID>.csv` storage keys,
  never uses a supplied filename as a path, rejects traversal/control names and
  NUL bytes, and stages outside the web root. The `s3` profile exposes a
  configuration-only adapter; real cloud integration is explicitly deferred.
- Limits are typed properties: allowed extensions, 5 MB application file limit,
  100,000 rows, UTF-8 charset, and a simple 20 uploads/minute per user/IP
  in-process limiter. This limiter is suitable only for the single-instance
  portfolio deployment.
- Upload audit events contain only identifiers, source type, mapping version,
  checksum, safe counters, or safe reason codes. They contain no CSV bytes,
  rows, filenames, passwords, tokens, or financial fields.

## Seeded local credentials

Set the variables in `.env.example` in the shell environment before local
startup. With those example values, the synthetic local accounts are:

- `admin@reconforge.local` / `ChangeMe123!` (`ADMIN`)
- `analyst@reconforge.local` / `ChangeMe123!` (`ANALYST`)

These credentials are local-development only.

## Tests added or extended

- Unit tests for filename/traversal policy, streamed checksum and generated
  storage keys, file-size handling, CSV headers/row count preflight, and upload
  rate limiting.
- PostgreSQL Testcontainers/MockMvc coverage for authentication, analyst upload
  access, unsafe/oversize input, staged metadata, duplicate content, concurrent
  duplicate races, no response storage key, and absence of CSV content from
  audit metadata/database schema.
- Flyway migration integration coverage now verifies all six Phase 2/3 tables
  and the three installed migrations (`V1`, `V2`, `V4`).

## Known risks and limitations

- The local environment has Java 8 only; Maven Enforcer correctly requires
  Java 21, so compilation and tests did not run.
- Docker Desktop's Linux engine is unavailable, preventing Compose, PostgreSQL,
  Testcontainers, Flyway migration, and HTTP upload smoke checks.
- The S3 profile is deliberately configuration-only and throws a clear error;
  no cloud SDK, account, or real object-storage integration is included.
- CSV preflight validates encoding, RFC 4180 structure, required headers, and
  row count only. Per-row dates, currencies, and amounts are intentionally
  deferred to the restartable Phase 4 batch import.
- File/metadata commit cannot be a single cross-resource transaction. If a
  local storage move fails after metadata persistence, the service removes the
  metadata and makes a best-effort key cleanup; Phase 4 will only process
  successfully staged batches.

## Verification status

- PRD, implementation plan, prior status, and Phases 1/2 code: reviewed before implementation
- `git diff --check`: passed after Phase 3 changes
- `mvnw.cmd clean verify`: executed with an isolated workspace Maven cache;
  failed at Maven Enforcer because detected Java is `1.8.0_271` and the project
  requires `[21,22)`. No compilation or tests ran.
- `docker compose up -d db`: executed; failed because
  `dockerDesktopLinuxEngine` is not available.
- `mvnw.cmd flyway:migrate -Dspring-boot.run.profiles=local`: executed with an
  isolated workspace Maven cache; the new Flyway Maven goal was resolved, then
  failed because Flyway requires Java 17+ and the active runtime is Java 8.
- Valid, duplicate, and invalid CSV HTTP smoke tests could not run because the
  application/database cannot start.
- `docker compose down`: executed; failed for the same unavailable Docker
  Linux engine.

## Immediate next action

Install/select a Java 21 JDK and start Docker Desktop's Linux engine. Then run
`mvnw.cmd clean verify`, `docker compose up -d db`, and
`mvnw.cmd flyway:migrate -Dspring-boot.run.profiles=local`; start the local
profile with the required environment variables, smoke-test a valid, duplicate,
and invalid CSV upload, and run `docker compose down`. Once those checks pass,
implement Phase 4 - Restartable CSV import batch.
