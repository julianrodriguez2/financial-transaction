-- Spring Batch 5 PostgreSQL metadata. Flyway owns the schema so empty databases
-- are reproducible and restart state is durable.
CREATE TABLE batch_job_instance (
    job_instance_id BIGINT NOT NULL PRIMARY KEY,
    version BIGINT,
    job_name VARCHAR(100) NOT NULL,
    job_key VARCHAR(32) NOT NULL,
    CONSTRAINT batch_job_inst_un UNIQUE (job_name, job_key)
);

CREATE TABLE batch_job_execution (
    job_execution_id BIGINT NOT NULL PRIMARY KEY,
    version BIGINT,
    job_instance_id BIGINT NOT NULL REFERENCES batch_job_instance (job_instance_id),
    create_time TIMESTAMP NOT NULL,
    start_time TIMESTAMP NULL,
    end_time TIMESTAMP NULL,
    status VARCHAR(10),
    exit_code VARCHAR(2500),
    exit_message VARCHAR(2500),
    last_updated TIMESTAMP,
    CONSTRAINT batch_job_inst_exec_fk FOREIGN KEY (job_instance_id)
        REFERENCES batch_job_instance (job_instance_id)
);

CREATE TABLE batch_job_execution_params (
    job_execution_id BIGINT NOT NULL REFERENCES batch_job_execution (job_execution_id),
    parameter_name VARCHAR(100) NOT NULL,
    parameter_type VARCHAR(100) NOT NULL,
    parameter_value VARCHAR(2500),
    identifying CHAR(1) NOT NULL,
    CONSTRAINT batch_job_execution_params_fk FOREIGN KEY (job_execution_id)
        REFERENCES batch_job_execution (job_execution_id)
);

CREATE TABLE batch_step_execution (
    step_execution_id BIGINT NOT NULL PRIMARY KEY,
    version BIGINT NOT NULL,
    step_name VARCHAR(100) NOT NULL,
    job_execution_id BIGINT NOT NULL REFERENCES batch_job_execution (job_execution_id),
    create_time TIMESTAMP NOT NULL,
    start_time TIMESTAMP NULL,
    end_time TIMESTAMP NULL,
    status VARCHAR(10),
    commit_count BIGINT,
    read_count BIGINT,
    filter_count BIGINT,
    write_count BIGINT,
    read_skip_count BIGINT,
    write_skip_count BIGINT,
    process_skip_count BIGINT,
    rollback_count BIGINT,
    exit_code VARCHAR(2500),
    exit_message VARCHAR(2500),
    last_updated TIMESTAMP,
    CONSTRAINT batch_job_exec_step_fk FOREIGN KEY (job_execution_id)
        REFERENCES batch_job_execution (job_execution_id)
);

CREATE TABLE batch_step_execution_context (
    step_execution_id BIGINT NOT NULL PRIMARY KEY REFERENCES batch_step_execution (step_execution_id),
    short_context VARCHAR(2500) NOT NULL,
    serialized_context TEXT
);

CREATE TABLE batch_job_execution_context (
    job_execution_id BIGINT NOT NULL PRIMARY KEY REFERENCES batch_job_execution (job_execution_id),
    short_context VARCHAR(2500) NOT NULL,
    serialized_context TEXT
);

CREATE SEQUENCE batch_step_execution_seq MAXVALUE 9223372036854775807 NO CYCLE;
CREATE SEQUENCE batch_job_execution_seq MAXVALUE 9223372036854775807 NO CYCLE;
CREATE SEQUENCE batch_job_seq MAXVALUE 9223372036854775807 NO CYCLE;

ALTER TABLE import_batches
    ADD COLUMN processed_records BIGINT NOT NULL DEFAULT 0;

CREATE TABLE transactions (
    id UUID PRIMARY KEY,
    import_batch_id UUID NOT NULL REFERENCES import_batches (id) ON DELETE RESTRICT,
    source_type VARCHAR(20) NOT NULL,
    external_transaction_id VARCHAR(255) NOT NULL,
    transaction_date DATE NOT NULL,
    amount NUMERIC(19,4) NOT NULL,
    currency CHAR(3) NOT NULL,
    description VARCHAR(1000) NOT NULL,
    reference VARCHAR(255) NOT NULL,
    normalized_reference VARCHAR(255) NOT NULL,
    duplicate_fingerprint CHAR(64) NOT NULL,
    source_row_number BIGINT NOT NULL,
    processing_status VARCHAR(30) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_transactions_import_row UNIQUE (import_batch_id, source_row_number),
    CONSTRAINT chk_transactions_source_type CHECK (source_type IN ('INTERNAL', 'EXTERNAL')),
    CONSTRAINT chk_transactions_amount_precision CHECK (amount = round(amount, 4)),
    CONSTRAINT chk_transactions_amount_range CHECK (amount > -100000000000000.0000 AND amount < 100000000000000.0000),
    CONSTRAINT chk_transactions_currency CHECK (currency ~ '^[A-Z]{3}$'),
    CONSTRAINT chk_transactions_row_number CHECK (source_row_number > 1),
    CONSTRAINT chk_transactions_status CHECK (processing_status IN ('IMPORTED', 'POTENTIAL_DUPLICATE')),
    CONSTRAINT chk_transactions_fingerprint CHECK (duplicate_fingerprint ~ '^[0-9a-f]{64}$')
);

CREATE INDEX idx_transactions_import_status ON transactions (import_batch_id, processing_status);
CREATE INDEX idx_transactions_source_external_id ON transactions (source_type, external_transaction_id);
CREATE INDEX idx_transactions_matching_fields
    ON transactions (source_type, transaction_date, amount, currency, normalized_reference);
CREATE INDEX idx_transactions_duplicate_fingerprint ON transactions (import_batch_id, duplicate_fingerprint);

CREATE TABLE import_row_errors (
    id UUID PRIMARY KEY,
    import_batch_id UUID NOT NULL REFERENCES import_batches (id) ON DELETE RESTRICT,
    source_row_number BIGINT NOT NULL,
    error_code VARCHAR(100) NOT NULL,
    safe_message VARCHAR(500) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_import_row_errors_import_row UNIQUE (import_batch_id, source_row_number),
    CONSTRAINT chk_import_row_errors_row_number CHECK (source_row_number > 1)
);

CREATE INDEX idx_import_row_errors_batch ON import_row_errors (import_batch_id, source_row_number);
