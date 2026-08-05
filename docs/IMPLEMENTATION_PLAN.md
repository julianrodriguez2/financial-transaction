# ReconForge implementation plan

## Repository assessment (2026-08-05)

The repository contains one file: `docs/prd.md` (the PRD referenced as
`docs/PRD.md` in the request). There is no application source, Maven wrapper or
`pom.xml`, database migration, Docker configuration, test suite, CI workflow,
README, or Git metadata in this directory. Consequently, there is no existing
code to reuse. The plan establishes a conventional modular monolith using the
technology required by the PRD.

## Architecture and decisions

ReconForge will be one Java 21 Spring Boot application and one PostgreSQL
database. Its API, scheduled/batch work, and administration are separate
modules/packages within the same deployable application. This is deliberately
small enough for a portfolio project while keeping its business boundaries
clear.

```text
REST controllers -> application services -> domain model/repositories -> PostgreSQL
                          |                       |
                          |                       +-> Flyway-managed schema
                          +-> Spring Batch jobs -> local file storage abstraction
```

Proposed root package: `com.reconforge`.

| Module/package | Responsibility |
| --- | --- |
| `common` | Problem Details, IDs, clock, pagination, exceptions, API error handling |
| `security` | authentication, role authorization, rate limiting, password/token handling |
| `user` | users and role administration |
| `audit` | append-only audit events and query API |
| `storage` | safe local file storage and optional S3-compatible adapter |
| `importing` | upload, CSV mapping/validation, import metadata, row errors |
| `transaction` | canonical imported transaction records and duplicate keys |
| `matching` | rule model, candidate selection, scoring, duplicate detection |
| `reconciliation` | job orchestration, results, manual resolution workflow |
| `reporting` | summaries and streaming CSV export |
| `batch` | Spring Batch job/configuration, readers, processors, writers, listeners |
| `config` | typed configuration, OpenAPI, Actuator, Jackson, security wiring |

Packages may have `api`, `application`, `domain`, and `infrastructure`
subpackages once a module needs them; avoid introducing a separate library or
microservice for each boundary. Controllers only map HTTP DTOs to application
services. JPA repositories remain infrastructure-facing; business matching and
state-transition rules stay in domain/application services.

Major technical choices:

- Use `UUID` primary keys, UTC `Instant` audit timestamps, and `LocalDate` for
  transaction dates. Every mutable aggregate has `created_at`, `updated_at`, and
  `@Version`; audit rows are append-only and have no update/delete API.
- Persist money as `numeric(19,4)` and construct it only from parsed strings.
  `BigDecimal` values are normalized to the currency scale using an explicit
  `RoundingMode` configured by the application; matching uses `compareTo`, not
  `equals`.
- Store imported source files outside the web root through a `FileStorage`
  interface. The default adapter writes to a configured local directory; an
  optional S3-compatible implementation is selected by profile. Database rows
  contain metadata, a SHA-256 checksum, and storage key—not file contents.
- Use Spring Batch metadata tables in PostgreSQL. Jobs receive immutable,
  identifying parameters (notably import batch IDs and a reconciliation run ID)
  and persist checkpoints. A unique database constraint and a transactional job
  launch guard prevent two active reconciliation runs for the same pair.
- Use database uniqueness and state transitions—not only in-memory locks—for
  idempotency. Upload checksums are unique per source system; transaction source
  keys are unique per import; reconciliation result pairs and manual links are
  unique. Repeated requests return the already-created resource where safe.
- Authenticate initially with stateless signed JWT bearer tokens issued by
  `/api/auth/login` and BCrypt/Argon2 password hashes. Authorization is enforced
  both with URL rules and service-level method security. This is a portfolio
  implementation; refresh tokens, SSO, and a separate identity provider are out
  of scope unless explicitly added later.
- Expose OpenAPI through springdoc, Actuator health/info/metrics only, and
  RFC 7807 responses. Keep management endpoints on a separately configurable
  port/path and do not expose sensitive health details in production.

### Cross-cutting integrity and security rules

1. **Financial precision:** amount and tolerance input are validated as decimal
   strings; currency must be ISO-4217 (initially a documented supported subset,
   e.g. USD/EUR/GBP). No float/double appears in the domain or API. Values of
   different currencies never match.
2. **Transactions/concurrency:** database writes that advance an import or
   reconciliation state run in a Spring transaction. Optimistic locking protects
   `ImportBatch`, `ReconciliationJob`, `ReconciliationResult`, `MatchingRule`,
   and `Resolution`; conflicts map to HTTP 409. Queries that claim unmatched
   rows must use a locking/claim strategy so a row cannot be matched twice.
3. **Batch restartability:** a chunk is committed atomically with its canonical
   transaction/error writes. Reader state is saved, processor/writer behavior is
   idempotent, and completed chunks are never reinserted on restart. Invalid
   rows are skipped only for classified validation exceptions and are recorded
   with row number and a safe error code.
4. **Duplicate prevention:** SHA-256 is calculated while staging an upload;
   its unique constraint is the final authority. The import is not launched
   until the file and metadata row commit. Transaction duplicate candidates use
   a deterministic fingerprint (source, external ID when present, date, amount,
   currency, normalized reference); detected duplicates are retained and
   classified rather than silently discarded.
5. **File security:** accept only configured `.csv` uploads after filename
   normalization, content-type advisory checking, binary/NUL-byte rejection,
   UTF-8 policy, size/row limits, and a safe generated storage key. Never use
   the user filename as a path. File download is not a first-release feature.
6. **Authorization/privacy:** analysts operate imports, their jobs, results, and
   reports; admins additionally manage rules and audit logs. Logs/audit events
   use IDs and summaries, never passwords, tokens, raw rows, or full sensitive
   descriptions. CSV export prefixes cells beginning with `=`, `+`, `-`, or `@`
   with an apostrophe to prevent formula execution. Apply simple configurable
   per-IP/user rate limits to login and upload endpoints.

## Delivery phases

Each phase is sequential. A phase includes migrations, automated tests, and
documentation for its scope; do not defer them to a final “cleanup” phase.
`./mvnw` below is created in Phase 1; on Windows use `mvnw.cmd`.

### Phase 1 — Bootstrap and runnable local foundation

**Goal:** create a reproducible Java 21 Spring Boot baseline that starts against
PostgreSQL and proves database migration discipline.

**Scope and deliverables:**

- Create Maven project/wrapper with Spring Web, Validation, Data JPA, Security,
  Batch, Flyway, Actuator, PostgreSQL, springdoc, test starter, Mockito,
  Spring Batch Test, and Testcontainers PostgreSQL dependencies. Pin compatible
  Spring Boot/Java 21 versions with Maven Enforcer.
- Add package skeleton, application entry point, `application.yml` plus local,
  test, and production-profile configuration, `@ConfigurationProperties`, UTC
  Jackson configuration, global RFC 7807 handler, and `/api/health` facade (or
  a documented health mapping backed by Actuator).
- Add `docker-compose.yml` for PostgreSQL only, `.env.example`, `.gitignore`,
  Checkstyle or Spotless, JaCoCo baseline, and a GitHub Actions build workflow.
- Add Flyway `V1__baseline.sql`: PostgreSQL extensions if needed, common
  conventions, Spring Batch metadata initialization strategy, and a schema
  history proof table only if necessary. Do not create speculative business
  tables yet.

**Dependencies:** none.

**Definition of done:** `docker compose up -d db` starts a disposable local
database, `mvn verify` compiles and tests, Flyway validates/migrates an empty
database, and the application returns health without exposing secrets.

**Tests:** application-context test; PostgreSQL Testcontainers migration test;
health/controller Problem Details smoke tests. No domain entities or jobs yet.

**Verification:** `docker compose up -d db`; `./mvnw clean verify`; `docker
compose down`.

### Phase 2 — Identity, authorization, and audit foundation

**Goal:** establish authenticated, role-based access and an immutable audit
trail before privileged business APIs exist.

**Scope and deliverables:**

- Implement `user` and `security` modules: `User`, `Role` (`ADMIN`, `ANALYST`),
  password encoder, JWT issuing/validation, current-user abstraction, method
  security, seedable development admin/analyst credentials, and login endpoint
  `POST /api/auth/login`. Add a guarded user-management API only if needed to
  demonstrate admin provisioning; otherwise seed users via migration/profile.
- Implement `audit`: `AuditEvent`, event type, actor ID, target type/ID, safe
  metadata JSON, request/correlation ID, `AuditService`, and admin-only
  paginated `GET /api/audit-events`.
- Add Flyway `V2__users_and_audit.sql` for `users`, `user_roles`, and
  `audit_events`, including email uniqueness, indexes, timestamp defaults, and
  append-only permissions/triggers where practical. Add `V3` only if JWT/session
  persistence is intentionally introduced; JWT itself needs no session table.
- Add security config for public login/health/OpenAPI as appropriate and deny by
  default; configure CORS explicitly rather than allowing all origins. Audit
  successful/failing login (without secrets) and privileged requests.

**Dependencies:** Phase 1.

**Definition of done:** unauthenticated privileged calls receive 401, analyst
calls to admin-only endpoints receive 403, passwords are hashed, audit records
cannot be modified through the app, and login can obtain a usable access token.

**Tests:** unit tests for JWT/password/audit metadata filtering; MockMvc or
WebTestClient authorization matrix; Testcontainers persistence/unique-email
tests; integration test confirming an admin audit query is paginated and an
analyst is forbidden.

**Verification:** `./mvnw clean verify`; `docker compose up -d db`; `./mvnw
spring-boot:run -Dspring-boot.run.profiles=local` followed by authenticated
health/login smoke checks; `docker compose down`.

### Phase 3 — Import registration and secure file staging

**Goal:** allow an analyst to safely register a source file exactly once, with
traceable metadata but without parsing its rows yet.

**Scope and deliverables:**

- Implement `storage` and `importing` upload services, local `FileStorage`,
  safe filename policy, streaming SHA-256 calculation, configurable file-size
  and row-limit guards, CSV preflight validation, and an optional
  `S3FileStorage` adapter behind a profile (adapter code/config only; no cloud
  account required).
- Add entities `ImportedFile`, `ImportBatch`, `ColumnMapping`, and import/file
  status enums. `ImportBatch` records source type (`INTERNAL`/`EXTERNAL`), owner,
  mapping version, status, counters, timestamps, and optimistic version.
- Add `POST /api/imports` multipart upload, `GET /api/imports`, and
  `GET /api/imports/{id}`. The request selects source type and a named mapping;
  response reports duplicate upload conflict or the existing import according to
  an explicitly documented idempotent response contract.
- Add Flyway `V4__imports_and_files.sql`: `import_batches`, `imported_files`,
  `column_mappings`, mapping fields/versioning, batch/file indexes, and a unique
  checksum constraint scoped to source system. Store only generated storage
  keys, checksums, supplied display names, and metadata.
- Add typed properties for storage root, allowed extensions, max bytes/max rows,
  accepted charset, and upload/login rate-limit values. Audit uploads.

**Dependencies:** Phase 2.

**Definition of done:** valid CSV is staged once, invalid extensions/filenames,
oversize/preflight failures, and duplicate content are handled safely; no
request can traverse the storage root; only authenticated analysts/admins can
use the APIs; and metadata survives a restart.

**Tests:** unit tests for filename, checksum, CSV preflight and storage-key
generation; integration tests using temporary storage plus PostgreSQL
Testcontainers for duplicate races; MockMvc multipart/security/rate-limit tests;
tests proving neither bytes nor CSV contents appear in logs/audit metadata.

**Verification:** `./mvnw clean verify`; `docker compose up -d db`; `./mvnw
flyway:migrate -Dspring-boot.run.profiles=local`; upload valid, duplicate, and
invalid sample CSV smoke cases; `docker compose down`.

### Phase 4 — Restartable CSV import batch

**Goal:** parse staged files into validated canonical transaction rows using a
restart-safe Spring Batch import job.

**Scope and deliverables:**

- Implement `transaction` domain entity with required PRD fields: external
  transaction ID, source system, date, `BigDecimal` amount, currency,
  description, account/merchant reference, import batch, processing status,
  source-row number, normalized reference, and duplicate fingerprint. Add
  `ImportRowError` for safe per-row failures.
- Implement `batch.importing`: job/step configuration, parameter validator,
  flat-file reader over `FileStorage`, mapping-aware tokenizer, item processor
  that validates dates/currency/amount/required fields, chunk writer, skip and
  retry policy, execution listener, and `ImportJobLauncher`.
- Add `POST /api/imports/{id}/start`, `GET /api/imports/{id}/progress`, and
  `POST /api/imports/{id}/restart` with strict state transitions. Launch
  parameters include import-batch ID and immutable checksum/mapping version;
  completed jobs reject restart and failed jobs restart the same instance.
- Add Flyway `V5__transactions_and_import_errors.sql`: `transactions`,
  `import_row_errors`, source-row uniqueness, indexes for import/source ID and
  matching fields, numeric precision/scale and currency constraints. Include
  batch/job state columns and the unique constraints needed for replay safety.
- Provide synthetic internal/external fixtures with valid, invalid, and duplicate
  rows and document the supported CSV headers/mapping format.

**Dependencies:** Phase 3 and PostgreSQL Spring Batch metadata from Phase 1.

**Definition of done:** a large enough fixture processes in chunks, valid rows
persist once, malformed rows are skipped and recorded, temporary configured
failures retry, a forced mid-job failure restarts without duplicate rows, and
progress/counters agree with stored records.

**Tests:** parser and money/currency unit tests; `@SpringBatchTest` success,
skip, retry, restart, and duplicate-writer tests; Testcontainers job integration
tests with the real Flyway schema; API authorization/state-transition tests.

**Verification:** `./mvnw clean verify`; `./mvnw test -Dtest='*Import*'`;
`docker compose up -d db`; run import fixture, force/restart a test failure,
and compare API counters with SQL counts; `docker compose down`.

### Phase 5 — Matching rules and deterministic reconciliation engine

**Goal:** build and prove the pure business logic that classifies transaction
relationships before scheduling it in a batch job.

**Scope and deliverables:**

- Implement `matching` value objects/services: `MatchingRule`, rule criteria,
  date/amount tolerances, deterministic candidate query/specification,
  weighted scoring, confidence bands, exact-ID/amount matching,
  reference/amount matching, and duplicate detection. Rule evaluation produces
  explainable score components, never opaque ML output.
- Define result statuses exactly as the PRD: `MATCHED`, `PROBABLE_MATCH`,
  `UNMATCHED_INTERNAL`, `UNMATCHED_EXTERNAL`, `DUPLICATE`, `INVALID`, and later
  `RESOLVED`. Clarify precedence: invalid imported rows are excluded from normal
  candidates; exact one-to-one matches win; ambiguity/duplicate candidates are
  classified before probable matching; unmatched is the final fallback.
- Add admin `GET/POST/PATCH /api/matching-rules` with validation and versioning.
  Rule changes create audit events and affect only future runs; a run snapshots
  its rule set/version.
- Add Flyway `V6__matching_rules.sql`: `matching_rules` (enabled, weights,
  tolerances, version, effective metadata) and `matching_rule_snapshots` or a
  JSON snapshot table. Enforce weight/tolerance bounds at database and API
  layers where feasible.

**Dependencies:** Phase 4 canonical transactions and Phase 2 admin/audit.

**Definition of done:** matching is deterministic for a fixed rule snapshot;
no cross-currency or one-to-many automatic match can occur; exact/probable/
duplicate/unmatched decisions have testable explanations; and only admins may
change rules.

**Tests:** focused JUnit parameterized tests for money scale, boundaries,
tolerance/date windows, score calculation, precedence, ambiguity, and duplicate
fingerprints; Mockito tests of candidate repository interactions; Testcontainers
rule version persistence; API security/audit tests.

**Verification:** `./mvnw clean verify`; `./mvnw test -Dtest='*Matching*'`;
run the matching fixture suite with a deterministic result snapshot; `docker
compose up -d db` and validate Flyway migrations; `docker compose down`.

### Phase 6 — Reconciliation job orchestration and durable results

**Goal:** execute reconciliation of one imported internal batch against one
external batch with safe concurrency, restartability, and complete statistics.

**Scope and deliverables:**

- Implement `ReconciliationJob` and `ReconciliationResult` aggregates,
statistics, result-side references, score/explanation, result status, and
optimistic locking. Persist a rule snapshot ID and both import-batch IDs.
- Implement `batch.reconciliation`: launch validator, candidate-reader/claim
strategy, processor invoking Phase 5 engine, chunk writer, final unmatched
writer, duplicate/invalid projection, listeners that update progress and final
statistics, retry/skip classification, and restart semantics. Job parameters
identify exactly one persisted reconciliation job/run.
- Add `POST /api/reconciliation-jobs` to create/start a run from one completed
internal and one completed external import, `GET /api/reconciliation-jobs`,
`GET /api/reconciliation-jobs/{id}`, and `POST /api/reconciliation-jobs/{id}/restart`.
Return 409 for the same active pair; allow a later intentional rerun only under
an explicit versioned-run policy.
- Add Flyway `V7__reconciliation_jobs_and_results.sql`: jobs, results, side
foreign keys, rule snapshot FK, progress totals, uniqueness for a result pair
and active pair/run, status/check constraints, matching indexes, and any
claim/checkpoint data needed by the implementation.
- Audit starts, completions, failures, and restarts without leaking amounts or
descriptions.

**Dependencies:** Phases 4–5.

**Definition of done:** only one active job exists for a batch pair; results are
one-to-one and durable; all PRD classifications are produced on fixtures; a
failed run restarts without changing completed results; counters and monetary
difference reconcile with detail rows; and attempts against unimported/mismatched
source types are rejected.

**Tests:** `@SpringBatchTest` classification and restart tests; Testcontainers
tests for concurrent launch requests and unique constraints; integration tests
for result/statistic accuracy; transaction rollback tests; controller
authorization/state-machine tests.

**Verification:** `./mvnw clean verify`; `./mvnw test -Dtest='*Reconciliation*'`;
with PostgreSQL, launch the paired fixture twice concurrently and assert one
409/one job, then force and restart a run; `docker compose down`.

### Phase 7 — Result review and manual exception resolution

**Goal:** give analysts a secure workflow to inspect, link, and resolve
exceptions while retaining full history.

**Scope and deliverables:**

- Implement result search/filter/pagination, comparison DTOs with both sides,
  `Resolution` and append-only `ResolutionHistory` (or immutable resolution
  events), manual-link validation, and a service-level state machine. Manual
  operations use `If-Match`/version or explicit expected version to prevent
  lost updates.
- Add `GET /api/reconciliation-results`, `GET /api/reconciliation-results/{id}`,
  `POST /api/reconciliation-results/{id}/manual-link`,
  `POST /api/reconciliation-results/{id}/resolve`, and
  `GET /api/reconciliation-results/{id}/history`. Analysts can work results;
  admins retain access. A manual link cannot reuse a transaction already linked
  in that run or bypass invalid/currency safeguards.
- Add Flyway `V8__resolutions.sql`: resolution records/history, actor FKs,
  notes with reasonable limits, expected versions, status indexes, and unique
  transaction-link constraints. Add audit events for manual links/resolutions.

**Dependencies:** Phase 6 and Phase 2 authentication/audit.

**Definition of done:** results are filterable and paginated; concurrent edits
fail cleanly rather than overwrite each other; manual linking honors the
one-to-one invariant; resolution notes/history are immutable; and resolved
results remain traceable to their original classification.

**Tests:** service unit tests for transition/invariant violations; MockMvc role
and validation tests; Testcontainers optimistic-lock and duplicate-manual-link
race tests; integration test of the full exception-review flow and audit trail.

**Verification:** `./mvnw clean verify`; `./mvnw test -Dtest='*Resolution*|*Result*'`;
run a two-user concurrent-resolution integration scenario; `docker compose up
-d db` and confirm paginated API queries; `docker compose down`.

### Phase 8 — Reporting, operational visibility, and API completion

**Goal:** expose safe usable reports and production-oriented operational
signals for the completed workflow.

**Scope and deliverables:**

- Implement reconciliation summary calculations and streaming CSV exporter;
  add `GET /api/reports/reconciliation/{jobId}/summary` and
  `GET /api/reports/reconciliation/{jobId}/export`. Enforce analyst/admin
  access, scope export to one run, apply RFC 4180 quoting and CSV formula
  injection protection, and audit each export.
- Finish OpenAPI annotations/examples, global pagination contract, Problem
  Details coverage, stable error codes, API versioning convention, and
  correlation IDs. Add Actuator health/info/metrics configuration, batch metrics,
  and safe operational logging.
- Add Flyway `V9__reporting_support.sql` only if materialized/export metadata is
  needed; prefer calculating summaries from durable results and avoid a
  speculative reporting table. If exports are asynchronous later, add an export
  job table then—first release exports synchronously in a bounded stream.
- Document API authentication, CSV format/mappings, local operation, and sample
  workflow in `README.md`.

**Dependencies:** Phase 7.

**Definition of done:** summaries match persisted results, exports are correct
and injection-safe, exports/audit endpoints obey roles, OpenAPI is usable, and
health/metrics reveal service and batch state without sensitive data.

**Tests:** report aggregation unit tests; CSV escaping/injection property or
parameterized tests; Testcontainers summary/export integration tests; security
tests for export/audit; OpenAPI/application-context smoke test.

**Verification:** `./mvnw clean verify`; `./mvnw test -Dtest='*Report*|*OpenApi*'`;
start PostgreSQL and application, export a synthetic run, and validate column
count/formula escaping; `docker compose down`.

### Phase 9 — End-to-end hardening and portfolio delivery

**Goal:** make the project easy to run, demonstrate, and assess from a clean
checkout without adding unnecessary infrastructure.

**Scope and deliverables:**

- Complete Docker Compose application+PostgreSQL configuration, Dockerfile,
  health checks, non-root container user, environment-only production secrets,
  and an example local profile. Do not add Kubernetes, queues, microservices,
  or real provider integrations.
- Finish CI stages: formatting, compile, unit tests, integration/Testcontainers
  tests, package, and optional dependency/security scan appropriate to the
  portfolio. Configure test separation/tags so local fast tests and full CI
  remain practical.
- Add end-to-end synthetic-data test: seed users, upload internal/external CSVs,
  import, reconcile, review/resolve an exception, export a report, and verify
  audit records. Add failure/restart, duplicate-upload, and concurrent-launch
  scenarios to the regression suite.
- Finalize README with architecture diagram, data model overview, setup,
  required environment variables, sample credentials, security notes,
  screenshots or API walkthrough, and a demonstration script. Review migrations
  from an empty database and ensure all public APIs are documented.

**Dependencies:** Phases 1–8.

**Definition of done:** a clean clone can run `docker compose up --build`, use
synthetic data end to end, pass the full test/build suite, and satisfy every PRD
definition-of-done item that is in scope. The demo contains no real financial or
personal data.

**Tests:** full Testcontainers PostgreSQL migration suite; end-to-end workflow;
Spring Batch restart/idempotency/concurrent-launch regression suite; endpoint
authorization matrix; container startup health check; optional OWASP dependency
scan with reviewed findings.

**Verification:** `docker compose up --build -d`; wait for health then run
`./mvnw clean verify`; run the documented demo workflow; `docker compose down
-v` only in disposable local development; verify CI passes on a clean branch.

## Testing strategy and quality gates

| Test type | Required coverage |
| --- | --- |
| Unit (JUnit 5/Mockito) | money parsing/comparison, mapping validation, matching/scoring, state machines, storage safeguards, report escaping |
| Integration (Spring + Testcontainers PostgreSQL) | Flyway from empty DB, repositories/constraints, API service transactions, actual PostgreSQL concurrency behavior |
| Spring Batch | job parameters, chunk commits, skip/retry, progress, failure/restart, idempotent writers, concurrent-job guard |
| Security | 401/403 matrix, admin-only rules/audit, analyst workflow, validation, login/upload throttling, no sensitive log/audit content |
| End to end | upload through export with synthetic files, all result classes, manual resolution, audit evidence |

Use real PostgreSQL through Testcontainers for database-sensitive tests; do not
rely on H2 for migrations, `numeric` semantics, locks, or JSON behavior. Run
tests with a fixed `Clock`, deterministic UUID generation where needed, and
stable matching-rule fixtures. Target meaningful branch coverage for matching,
state transitions, and file handling; use JaCoCo as a guardrail rather than an
artificial blanket percentage.

## PRD ambiguities, risks, and documented assumptions

| Item | Assumption / mitigation |
| --- | --- |
| CSV layouts and “configurable mappings” | Ship named, admin-managed logical mappings for a documented canonical CSV header set. Arbitrary user-defined expressions and Excel import are out of scope. Mapping is versioned and snapshotted on import. |
| “Duplicate file” scope | SHA-256 is unique per source system across retained imports. A user receives a conflict or existing resource rather than a silent duplicate. A later deliberate re-import needs an admin-only, separately audited override only if added. |
| External transaction ID | It may be blank for source layouts that lack one; deterministic fingerprint and source-row uniqueness handle it. Exact-ID matching requires a populated ID. |
| Currency/rounding | First release supports ISO-4217 codes configured in properties and stores four decimal places. Inputs exceeding permitted scale are rejected unless an explicit documented rounding policy is introduced. Cross-currency conversion is out of scope. |
| Matching weights and confidence | Default rules, thresholds, and tolerances are seeded. Score semantics and precedence are fixed/documented; configuration applies only to future jobs through snapshots. |
| Same transaction in multiple runs | A transaction may appear in historical runs, but it can have only one result/manual link within one run. Reruns are explicit versions, never overwrites. |
| Login design | JWT bearer access tokens and seeded local credentials demonstrate security. MFA, reset emails, refresh-token rotation, account lifecycle, and external IdP are not first-release requirements. |
| Rate limiting | A lightweight in-process configurable limiter is adequate for the one-instance portfolio deployment. It is explicitly not distributed-rate-limit infrastructure. |
| File malware scanning | Not required by the PRD. Strict CSV validation/storage isolation is included; antivirus integration remains a future enhancement. |
| “Object storage” | Local storage is the default required abstraction. S3-compatible adapter is optional and not exercised against a real cloud service. |
| Batch contention | Spring Batch metadata plus a database active-pair constraint is the source of truth. A second instance observes conflict; no external distributed lock is introduced. |

## Completion checklist

Before declaring the project complete, re-run the Phase 9 verification on an
empty Docker volume and confirm: migration order is forward-only; all result
statuses are demonstrated; no floating-point amounts exist in domain code;
restart/concurrency/duplicate tests pass; all endpoints return Problem Details
on failures; authorization and audit tests pass; and README instructions work
from a clean checkout.
