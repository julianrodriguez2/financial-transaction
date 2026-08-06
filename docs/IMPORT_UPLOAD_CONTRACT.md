# Import upload contract

`POST /api/imports` accepts `multipart/form-data` with these fields:

- `file`: a non-empty CSV file
- `sourceType`: `INTERNAL` or `EXTERNAL`
- `mapping`: a named mapping valid for that source type; Phase 3 seeds
  `canonical-internal` and `canonical-external`, both at version `1`

The request requires an `ADMIN` or `ANALYST` JWT bearer token. The file is
streamed to an isolated staging directory, hashed with SHA-256, checked for
size, binary/NUL bytes, charset, CSV structure, header compatibility, and row
count before it is registered. It is not parsed into transactions in this
phase.

## Duplicate/idempotency contract

The system treats the SHA-256 checksum plus `sourceType` as the idempotency
key. The database unique constraint is the final authority, including for
concurrent requests.

- The first valid file for a source type returns `201 Created` with its import
  resource and a `Location` header.
- Re-uploading identical bytes for the same source type returns `409 Conflict`
  as RFC 7807 Problem Details. The response contains only `existingImportId`,
  `sourceType`, and checksum; it does not create another batch or process the
  file again.
- Identical bytes uploaded once as `INTERNAL` and once as `EXTERNAL` are
  distinct registrations and may both return `201`.

Uploads with unsafe names, unsupported types, invalid CSV/header mapping,
oversize content, or rate-limit exhaustion are rejected before a stored file
or import record is created. User-supplied filenames never become paths or
storage keys.
