# Project status

## Current repository state

Phases 1 and 2 are implementation-complete. The project is a Java 21 Spring
Boot modular monolith with Maven, PostgreSQL Compose, Flyway, Testcontainers,
quality tooling, an authenticated JWT security foundation, and append-only audit
persistence. No transaction imports, reconciliation logic, matching rules, or
batch jobs have been created.

Phase 2 adds `User`/`Role`, BCrypt password hashes, stateless JWT issuance and
validation, a current-user abstraction, method security, request correlation,
explicit CORS, local-only user seeding, and an admin audit-query endpoint.

## Current phase

Phase 2 - Identity, authorization, and audit foundation is implementation-
complete. Runtime verification is blocked by missing local prerequisites.

## Completed phases

- Pre-project repository inspection and PRD analysis
- Phase-based implementation plan and risk/assumption record
- Phase 1 - Bootstrap, configuration, Flyway baseline, health, and test scaffolding
- Phase 2 - Identity, JWT authorization, local user seeding, and audit foundation

## Pending phases

1. Complete runtime verification for Phases 1 and 2 after Java 21 and Docker Desktop are available
2. Phase 3 - Import registration and secure file staging
3. Phase 4 - Restartable CSV import batch
4. Phase 5 - Matching rules and deterministic reconciliation engine
5. Phase 6 - Reconciliation job orchestration and durable results
6. Phase 7 - Result review and manual exception resolution
7. Phase 8 - Reporting, operational visibility, and API completion
8. Phase 9 - End-to-end hardening and portfolio delivery

## Architecture decisions

- Authentication is stateless JWT bearer authentication signed with an HMAC-SHA
  key supplied by `RECONFORGE_JWT_SECRET`; production has no committed signing
  secret.
- Passwords are stored only as BCrypt hashes (strength 12). JWTs, passwords,
  authorization headers, cookies, e-mail addresses, amounts, descriptions, and
  content-like metadata values are redacted from audit metadata.
- Security is default-deny. Only login, health, Actuator health, and OpenAPI/
  Swagger resources are public. Audit queries require authentication at the
  route and `ADMIN` authority through method security.
- CORS is explicit and property-driven; no origin is allowed by default.
- Audit events use PostgreSQL `jsonb`, immutable JPA mapping, no write API, and
  an `UPDATE`/`DELETE`-blocking database trigger. Audit writes use a separate
  transaction so failed login attempts are retained.
- Local seed users are created only with the `local` profile and only if their
  normalized e-mail does not already exist.

## Seeded local credentials

Set the variables in `.env.example` in the shell environment before local
startup. With those example values, the seeded accounts are:

- `admin@reconforge.local` / `ChangeMe123!` (`ADMIN`)
- `analyst@reconforge.local` / `ChangeMe123!` (`ANALYST`)

These are synthetic local-development credentials only; they must not be used
outside local development.

## Known risks and limitations

- The local environment has Java 8 only. Maven Enforcer correctly requires
  Java 21, so compilation and tests cannot run until a JDK 21 is available.
- Docker Desktop is installed but its Linux engine is not running. The request
  to start it was declined, so PostgreSQL Compose and Testcontainers tests could
  not run.
- JWT refresh tokens, token revocation, password reset, MFA, external identity
  providers, user-management endpoints, and distributed rate limiting are out
  of scope for this phase.
- The local profile requires `RECONFORGE_JWT_SECRET`,
  `RECONFORGE_LOCAL_ADMIN_PASSWORD`, and `RECONFORGE_LOCAL_ANALYST_PASSWORD` as
  environment variables. The committed `.env.example` provides synthetic local
  values, but Spring Boot does not automatically load `.env` files.
- CSV layouts, mapping semantics, currency policy, matching scores, and
  tolerance defaults remain unresolved PRD choices for later phases.

## Verification status

- Required document and Phase 1 code review: passed
- `docker compose config --quiet`: passed
- `git diff --check`: passed
- Maven Wrapper version/download check: passed with Maven 3.9.9
- `mvnw.cmd clean verify`: attempted after Phase 2; Maven Enforcer rejected the
  detected Java 8 runtime (`1.8.0_271`) because the required range is `[21,22)`
- `docker compose up -d db`: attempted; blocked by unavailable Docker Desktop
  Linux engine pipe
- `mvnw.cmd spring-boot:run -Dspring-boot.run.profiles=local`: attempted;
  blocked by the same Java 21 Enforcer requirement, so login smoke checks could
  not run
- `docker compose down`: attempted; blocked by the unavailable Docker engine
- Unit, Spring MVC security, Flyway/PostgreSQL, and Testcontainers tests: added
  but not executed because Java 21 and Docker are unavailable
- `spotless:check`: attempted; blocked because the Spotless plugin itself
  requires Java 11+ while this environment has Java 8

## Immediate next action

Make a Java 21 JDK available and start Docker Desktop's Linux engine. Then run
`mvnw.cmd clean verify`, `docker compose up -d db`, and
`mvnw.cmd spring-boot:run -Dspring-boot.run.profiles=local` with the required
local environment variables; perform login and authorization smoke checks; and
run `docker compose down`. Once those pass, implement Phase 3 - Import
registration and secure file staging.
