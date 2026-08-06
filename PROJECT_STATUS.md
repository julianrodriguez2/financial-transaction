# Project status

## Current repository state

Phases 1 through 5 are implementation-complete. ReconForge now provides safe
CSV import, restartable transaction ingestion, versioned matching-rule
management, immutable rule snapshots, and a pure deterministic matching engine.
It does not yet persist reconciliation results or run a reconciliation batch.

## Current phase

Phase 5 - Matching rules and deterministic reconciliation engine is
implementation-complete. Runtime verification remains blocked by local Java
and Docker prerequisites.

## Completed phases

- Phase 1 - Bootstrap, Flyway baseline, health, quality tooling, and CI
- Phase 2 - JWT identity, authorization, local users, and audit foundation
- Phase 3 - Secure import registration and local file staging
- Phase 4 - Restartable CSV import batch, transactions, and safe row errors
- Phase 5 - Versioned matching rules, immutable snapshots, and deterministic matching logic

## Pending phases

1. Complete runtime verification for Phases 1 through 5 after Java 21 and Docker Desktop are available
2. Phase 6 - Reconciliation job orchestration and durable results
3. Phase 7 - Result review and manual exception resolution
4. Phase 8 - Reporting, operational visibility, and API completion
5. Phase 9 - End-to-end hardening and portfolio delivery

## Phase 5 decisions

- `V6__matching_rules.sql` creates versioned `matching_rules` and append-only
  `matching_rule_snapshots`. Every creation or PATCH creates a snapshot; later
  rule versions cannot alter an earlier snapshot.
- Rules contain date/amount tolerances, four decimal-safe weights, and a
  probable-match threshold. Amounts and scores use `BigDecimal`; tolerance
  scale is four decimals, score scale is two decimals, and weights must total
  exactly 100.
- The matching engine returns only these statuses: `MATCHED`,
  `PROBABLE_MATCH`, `UNMATCHED_INTERNAL`, `UNMATCHED_EXTERNAL`, `DUPLICATE`,
  `INVALID`, and `RESOLVED`. `RESOLVED` is reserved for the Phase 7 manual
  workflow and is not automatically emitted.
- Precedence is fixed: invalid rows are excluded; exact unique ID-and-amount
  matches win; repeated fingerprints and multi-candidate ambiguity become
  `DUPLICATE`; unique eligible weighted candidates at threshold become
  `PROBABLE_MATCH`; then each remaining side is unmatched.
- Cross-currency pairs are never candidates. Exact/probable matching uses
  one-to-one degree checks, so one transaction is never automatically matched
  to several transactions. Inputs and output decisions are sorted by UUID,
  making the same snapshot/input set deterministic.
- Probable scoring is explainable: external ID, normalized reference, amount
  closeness within tolerance, and date closeness within tolerance each record
  awarded points. Candidate repository access is behind an explicit boundary;
  Phase 6 will provide the PostgreSQL candidate query and persist decisions.
- `GET`, `POST`, and `PATCH /api/matching-rules` require `ADMIN` at both route
  and method-security layers. PATCH supersedes the active row and creates the
  next immutable rule version/snapshot. Creation and revision are audited using
  safe IDs and versions only.

## Tests added or extended

- Unit tests for rule scale/weight validation, exact/probable score/explanation,
  tolerance behavior, invalid precedence, cross-currency rejection, ambiguity,
  deterministic ordering, and candidate-repository delegation.
- PostgreSQL Testcontainers/MockMvc test for admin-only rule APIs, rule version
  persistence, immutable snapshot creation, and audit events.
- Flyway integration coverage now includes `V6`, matching-rule tables, and
  five installed migrations (`V1`, `V2`, `V4`, `V5`, `V6`).

## Known limitations

- The engine is deliberately pure and does not write reconciliation results;
  Phase 6 will orchestrate it in a restartable job and use snapshot IDs.
- Candidate selection exposes a deterministic query boundary but has no JPA
  adapter yet because no reconciliation run exists in this phase.
- The local environment has Java 8 only; the Maven Enforcer requires Java 21.
  Docker Desktop's Linux engine is also unavailable.
- Full runtime verification, Flyway migration against PostgreSQL, and the
  deterministic fixture suite could not execute in this environment.

## Verification status

- PRD, implementation plan, current status, and Phase 1-4 code: reviewed before implementation
- `git diff --check`: passed after Phase 5 changes
- `docker compose config --quiet`: passed
- `mvnw.cmd clean verify`: executed with an isolated workspace Maven cache;
  blocked by Maven Enforcer because Java `1.8.0_271` is outside `[21,22)`.
- `mvnw.cmd test -Dtest='*Matching*'`: executed; blocked at the same Java 21
  Enforcer gate before compilation or tests.
- `docker compose up -d db`: executed; failed because
  `dockerDesktopLinuxEngine` is unavailable.
- Flyway migration validation and deterministic fixture execution could not
  run because PostgreSQL and Java 21 are unavailable.
- `docker compose down`: executed; failed for the same unavailable Docker
  Linux engine.

## Immediate next action

Select/install Java 21 and start Docker Desktop's Linux engine. Run
`mvnw.cmd clean verify`, `mvnw.cmd test -Dtest='*Matching*'`, start PostgreSQL,
validate Flyway from an empty database, and execute the deterministic matching
fixtures. Then implement Phase 6 - Reconciliation job orchestration and durable
results.
