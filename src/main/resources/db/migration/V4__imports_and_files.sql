CREATE TABLE column_mappings (
    id UUID PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    source_type VARCHAR(20) NOT NULL,
    mapping_version INTEGER NOT NULL,
    required_headers JSONB NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_column_mappings_name_source_version UNIQUE (name, source_type, mapping_version),
    CONSTRAINT chk_column_mappings_source_type CHECK (source_type IN ('INTERNAL', 'EXTERNAL')),
    CONSTRAINT chk_column_mappings_version CHECK (mapping_version > 0),
    CONSTRAINT chk_column_mappings_headers_array CHECK (jsonb_typeof(required_headers) = 'array')
);

CREATE INDEX idx_column_mappings_lookup
    ON column_mappings (name, source_type, enabled, mapping_version DESC);

CREATE TABLE import_batches (
    id UUID PRIMARY KEY,
    owner_id UUID NOT NULL REFERENCES users (id) ON DELETE RESTRICT,
    source_type VARCHAR(20) NOT NULL,
    column_mapping_id UUID NOT NULL REFERENCES column_mappings (id) ON DELETE RESTRICT,
    column_mapping_version INTEGER NOT NULL,
    status VARCHAR(30) NOT NULL,
    total_records BIGINT NOT NULL DEFAULT 0,
    invalid_records BIGINT NOT NULL DEFAULT 0,
    duplicate_records BIGINT NOT NULL DEFAULT 0,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_import_batches_source_type CHECK (source_type IN ('INTERNAL', 'EXTERNAL')),
    CONSTRAINT chk_import_batches_status CHECK (status IN ('STAGED', 'IMPORTING', 'IMPORTED', 'FAILED')),
    CONSTRAINT chk_import_batches_counters_nonnegative CHECK (
        total_records >= 0 AND invalid_records >= 0 AND duplicate_records >= 0
    )
);

CREATE INDEX idx_import_batches_owner_created_at ON import_batches (owner_id, created_at DESC);
CREATE INDEX idx_import_batches_source_status ON import_batches (source_type, status);

CREATE TABLE imported_files (
    id UUID PRIMARY KEY,
    import_batch_id UUID NOT NULL UNIQUE REFERENCES import_batches (id) ON DELETE RESTRICT,
    source_type VARCHAR(20) NOT NULL,
    storage_key VARCHAR(255) NOT NULL UNIQUE,
    display_name VARCHAR(255) NOT NULL,
    checksum CHAR(64) NOT NULL,
    byte_size BIGINT NOT NULL,
    row_count BIGINT NOT NULL,
    charset VARCHAR(40) NOT NULL,
    status VARCHAR(30) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_imported_files_source_checksum UNIQUE (source_type, checksum),
    CONSTRAINT chk_imported_files_source_type CHECK (source_type IN ('INTERNAL', 'EXTERNAL')),
    CONSTRAINT chk_imported_files_status CHECK (status IN ('STAGED', 'REJECTED', 'DELETED')),
    CONSTRAINT chk_imported_files_byte_size_nonnegative CHECK (byte_size >= 0),
    CONSTRAINT chk_imported_files_row_count_nonnegative CHECK (row_count >= 0),
    CONSTRAINT chk_imported_files_checksum_hex CHECK (checksum ~ '^[0-9a-f]{64}$')
);

CREATE INDEX idx_imported_files_batch ON imported_files (import_batch_id);

INSERT INTO column_mappings (id, name, source_type, mapping_version, required_headers)
VALUES
    ('00000000-0000-0000-0000-000000000101', 'canonical-internal', 'INTERNAL', 1,
     '["externalTransactionId", "transactionDate", "amount", "currency", "description", "reference"]'::jsonb),
    ('00000000-0000-0000-0000-000000000102', 'canonical-external', 'EXTERNAL', 1,
     '["externalTransactionId", "transactionDate", "amount", "currency", "description", "reference"]'::jsonb);
