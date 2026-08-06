# ReconForge

ReconForge is a portfolio-scale Java 21 financial transaction reconciliation
engine. It stages synthetic CSV files, imports canonical transactions with
Spring Batch, applies versioned matching rules, records durable reconciliation
results, supports analyst review, and exports one reconciliation run as CSV.

## Local setup

Prerequisites: JDK 21, Docker Desktop with the Linux engine enabled, and no
local PostgreSQL installation.

```bash
cp .env.example .env
docker compose up -d db
./mvnw clean verify
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```

On Windows, use `mvnw.cmd`. Stop the database with `docker compose down`.

The local profile seeds these users; set the corresponding values in `.env`:

| Role | Email | Password environment variable |
| --- | --- | --- |
| Administrator | `admin@reconforge.local` | `RECONFORGE_LOCAL_ADMIN_PASSWORD` |
| Analyst | `analyst@reconforge.local` | `RECONFORGE_LOCAL_ANALYST_PASSWORD` |

## Authentication and API convention

Obtain a bearer token:

```bash
curl -X POST http://localhost:8080/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"email":"analyst@reconforge.local","password":"replace-me"}'
```

Send `Authorization: Bearer <accessToken>` on protected requests. The current
additive contract is API v1, identified by `X-API-Version: v1`; a future
breaking contract will use a new URL version. Send an optional safe
`X-Request-ID` to correlate API responses and audit events.

OpenAPI is available at `/swagger-ui/index.html` and `/v3/api-docs`. RFC 7807
responses contain an `instance`, a stable `code`, and request correlation ID.

## CSV imports

Only UTF-8 `.csv` files are accepted. The seeded `canonical-internal` and
`canonical-external` mappings require these headers:

```text
externalTransactionId,transactionDate,amount,currency,description,reference
```

`transactionDate` is ISO-8601 (`YYYY-MM-DD`), money is a decimal string stored
at four decimal places, and currency is a three-letter uppercase ISO code.
Files are size/row-limited, checksum-deduplicated per source, and stored outside
the web root. File contents are never stored in PostgreSQL.

## Sample workflow

1. Log in as an analyst.
2. Upload one `INTERNAL` and one `EXTERNAL` CSV through `POST /api/imports`.
3. Start and wait for each import using `/api/imports/{id}/start` and progress.
4. Create/select a matching-rule snapshot, then start a reconciliation job.
5. Review exceptions through `/api/reconciliation-results`.
6. Use a result's `reviewVersion` as `expectedVersion` to manually link or
   resolve an exception. Original result classifications remain immutable.
7. Retrieve a summary or download the CSV report:

```bash
curl http://localhost:8080/api/reports/reconciliation/<job-id>/summary \
  -H 'Authorization: Bearer <accessToken>'

curl -o reconciliation.csv \
  http://localhost:8080/api/reports/reconciliation/<job-id>/export \
  -H 'Authorization: Bearer <accessToken>'
```

Reports calculate directly from durable result rows. CSV has 20 quoted RFC 4180
columns, is scoped to exactly one run, and prefixes formula-like cell values
(`=`, `+`, `-`, `@`) with an apostrophe before export.

## Operations and safety

- `/api/health` and `/actuator/health` are safe public health checks.
- `/actuator/info` and `/actuator/metrics` require an administrator token.
- Reconciliation running/failed gauges are published as
  `reconforge.batch.reconciliation.*`.
- Audit events are append-only and omit passwords, tokens, source rows,
  descriptions, amounts, and report contents.
- Reconciliation results and resolution history are database-enforced
  append-only; resolutions use explicit optimistic concurrency versions.

This project intentionally has no microservices, Kubernetes, real banking
connections, real payment processing, or real customer data.
