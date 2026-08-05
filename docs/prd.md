# Product Requirements Document: ReconForge

## 1. Product Overview

ReconForge is a financial transaction reconciliation platform that compares imported external transaction records against internal system records.

The application will identify:

- Exact matches
- Probable matches
- Missing transactions
- Amount or date mismatches
- Duplicate transactions
- Invalid records

The primary purpose of the project is to demonstrate production-oriented Java backend development, batch processing, data integrity, testing, and failure recovery.

## 2. Target Users

### Operations Analyst

- Uploads transaction files
- Reviews reconciliation results
- Resolves exceptions
- Downloads reports

### Administrator

- Manages users
- Configures matching rules
- Reviews audit logs
- Monitors failed jobs

## 3. Core User Flow

1. A user uploads an internal transaction CSV.
2. The user uploads an external processor or bank CSV.
3. The system validates and stores both files.
4. A background reconciliation job processes the records.
5. Transactions are classified as matched, probable match, unmatched, duplicate, or invalid.
6. The user reviews and resolves exceptions.
7. The user exports a reconciliation report.

## 4. Functional Requirements

### Authentication and Authorization

- Users can log in securely.
- Roles include `ADMIN` and `ANALYST`.
- Analysts can manage reconciliation jobs and results.
- Administrators can also manage configuration and view audit logs.

### File Imports

- Accept CSV files through a multipart upload endpoint.
- Support configurable column mappings.
- Validate required fields, formats, amounts, currencies, and dates.
- Store import metadata and per-row validation errors.
- Prevent duplicate file processing using a file checksum.
- Reject files exceeding configured size and row limits.

### Transaction Data

Each transaction should contain:

- External transaction ID
- Source system
- Transaction date
- Amount
- Currency
- Description
- Account or merchant reference
- Import batch
- Processing status

Financial amounts must use `BigDecimal`, never floating-point types.

### Reconciliation

The matching engine must support:

- Exact ID and amount matching
- Reference and amount matching
- Date tolerance
- Amount tolerance
- Configurable weighted matching rules
- Duplicate detection
- Probable-match confidence scores

Possible result statuses:

- `MATCHED`
- `PROBABLE_MATCH`
- `UNMATCHED_INTERNAL`
- `UNMATCHED_EXTERNAL`
- `DUPLICATE`
- `INVALID`
- `RESOLVED`

### Batch Processing

- Use Spring Batch for import and reconciliation jobs.
- Process records in chunks.
- Track job progress and statistics.
- Support retry for temporary failures.
- Skip invalid rows while recording errors.
- Allow failed jobs to restart without duplicating completed work.
- Prevent the same reconciliation job from running concurrently.

### Exception Review

Users can:

- Filter and paginate results
- View both sides of a comparison
- Manually link two transactions
- Mark an exception as resolved
- Add resolution notes
- View resolution history

### Reporting

The system must provide:

- Total records processed
- Matched and unmatched totals
- Duplicate totals
- Invalid-record totals
- Total monetary difference
- Match percentage
- CSV export of reconciliation results

### Audit Logging

Record important actions including:

- Login
- File upload
- Job start, completion, and failure
- Rule changes
- Manual matches
- Exception resolutions
- Report exports

Audit records must be append-only.

## 5. Technical Requirements

### Backend

- Java 21
- Spring Boot
- Spring Web
- Spring Security
- Spring Data JPA
- Spring Batch
- Bean Validation
- PostgreSQL
- Flyway
- OpenAPI
- Spring Boot Actuator

### Supporting Infrastructure

- Docker Compose
- Local object-storage abstraction for uploaded files
- Optional S3-compatible storage adapter
- GitHub Actions CI

### Testing

- JUnit 5
- Mockito
- Testcontainers
- Integration tests using PostgreSQL
- Spring Batch job tests
- Authorization tests
- Reconciliation rule tests
- Restart and idempotency tests

## 6. Core Data Model

Primary entities:

- `User`
- `ImportBatch`
- `ImportedFile`
- `Transaction`
- `ReconciliationJob`
- `ReconciliationResult`
- `MatchingRule`
- `Resolution`
- `AuditEvent`

All persistent entities should include timestamps. Important records should use optimistic locking where appropriate.

## 7. API Areas

The REST API should include:

- `/api/auth`
- `/api/imports`
- `/api/reconciliation-jobs`
- `/api/reconciliation-results`
- `/api/matching-rules`
- `/api/reports`
- `/api/audit-events`
- `/api/health`

Use pagination for collection endpoints and RFC 7807 Problem Details for API errors.

## 8. Security Requirements

- Hash passwords using a secure password encoder.
- Enforce server-side authorization.
- Validate file type, file size, and filenames.
- Do not log passwords, tokens, file contents, or sensitive financial data.
- Protect against CSV formula injection in exported files.
- Apply upload and API rate limits.
- Store secrets only in environment variables.
- Use secure production cookie or token settings.

## 9. Non-Goals

The first release will not:

- Connect to real banks
- Process real payments
- Store real customer financial information
- Support accounting journal entries
- Support multiple organizations
- Use machine learning for transaction matching

Synthetic demonstration data must be used.

## 10. Definition of Done

The project is complete when:

- A user can upload two supported CSV files.
- A Spring Batch job imports and reconciles the records.
- Exact, probable, duplicate, unmatched, and invalid results are produced.
- Failed jobs can restart safely.
- Users can manually resolve reconciliation exceptions.
- Reports can be exported.
- Authorization and audit logging are implemented.
- Database migrations work from an empty database.
- Core workflows have automated integration tests.
- Docker Compose starts the complete local environment.
- CI passes formatting, compilation, tests, and build checks.
- The README contains setup instructions, architecture documentation, sample credentials, screenshots, and a demonstration workflow.
