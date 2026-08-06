CREATE TABLE reconciliation_jobs (
    id UUID PRIMARY KEY,
    internal_import_batch_id UUID NOT NULL REFERENCES import_batches (id) ON DELETE RESTRICT,
    external_import_batch_id UUID NOT NULL REFERENCES import_batches (id) ON DELETE RESTRICT,
    matching_rule_snapshot_id UUID NOT NULL REFERENCES matching_rule_snapshots (id) ON DELETE RESTRICT,
    rerun_number INTEGER NOT NULL,
    status VARCHAR(30) NOT NULL,
    processed_results BIGINT NOT NULL DEFAULT 0,
    total_results BIGINT NOT NULL DEFAULT 0,
    matched_results BIGINT NOT NULL DEFAULT 0,
    probable_results BIGINT NOT NULL DEFAULT 0,
    unmatched_internal_results BIGINT NOT NULL DEFAULT 0,
    unmatched_external_results BIGINT NOT NULL DEFAULT 0,
    duplicate_results BIGINT NOT NULL DEFAULT 0,
    invalid_results BIGINT NOT NULL DEFAULT 0,
    total_monetary_difference NUMERIC(19,4) NOT NULL DEFAULT 0,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    started_at TIMESTAMPTZ NULL,
    completed_at TIMESTAMPTZ NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_reconciliation_jobs_pair_rerun UNIQUE (internal_import_batch_id, external_import_batch_id, rerun_number),
    CONSTRAINT chk_reconciliation_jobs_distinct_batches CHECK (internal_import_batch_id <> external_import_batch_id),
    CONSTRAINT chk_reconciliation_jobs_status CHECK (status IN ('PENDING', 'RUNNING', 'COMPLETED', 'FAILED')),
    CONSTRAINT chk_reconciliation_jobs_rerun CHECK (rerun_number > 0),
    CONSTRAINT chk_reconciliation_jobs_counters CHECK (
        processed_results >= 0 AND total_results >= 0 AND matched_results >= 0 AND probable_results >= 0
        AND unmatched_internal_results >= 0 AND unmatched_external_results >= 0
        AND duplicate_results >= 0 AND invalid_results >= 0
    ),
    CONSTRAINT chk_reconciliation_jobs_monetary_scale CHECK (total_monetary_difference = round(total_monetary_difference, 4))
);

CREATE UNIQUE INDEX uq_reconciliation_jobs_active_pair
    ON reconciliation_jobs (internal_import_batch_id, external_import_batch_id)
    WHERE status IN ('PENDING', 'RUNNING');
CREATE INDEX idx_reconciliation_jobs_status_created ON reconciliation_jobs (status, created_at DESC);

CREATE TABLE reconciliation_results (
    id UUID PRIMARY KEY,
    reconciliation_job_id UUID NOT NULL REFERENCES reconciliation_jobs (id) ON DELETE RESTRICT,
    internal_transaction_id UUID NULL REFERENCES transactions (id) ON DELETE RESTRICT,
    external_transaction_id UUID NULL REFERENCES transactions (id) ON DELETE RESTRICT,
    status VARCHAR(30) NOT NULL,
    confidence_score NUMERIC(5,2) NOT NULL DEFAULT 0,
    explanation JSONB NOT NULL,
    amount_difference NUMERIC(19,4) NULL,
    result_key CHAR(64) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_reconciliation_results_job_key UNIQUE (reconciliation_job_id, result_key),
    CONSTRAINT chk_reconciliation_results_status CHECK (status IN ('MATCHED', 'PROBABLE_MATCH', 'UNMATCHED_INTERNAL', 'UNMATCHED_EXTERNAL', 'DUPLICATE', 'INVALID', 'RESOLVED')),
    CONSTRAINT chk_reconciliation_results_score CHECK (confidence_score >= 0 AND confidence_score <= 100),
    CONSTRAINT chk_reconciliation_results_explanation CHECK (jsonb_typeof(explanation) = 'object'),
    CONSTRAINT chk_reconciliation_results_key CHECK (result_key ~ '^[0-9a-f]{64}$')
);

CREATE UNIQUE INDEX uq_reconciliation_result_internal_side
    ON reconciliation_results (reconciliation_job_id, internal_transaction_id)
    WHERE internal_transaction_id IS NOT NULL;
CREATE UNIQUE INDEX uq_reconciliation_result_external_side
    ON reconciliation_results (reconciliation_job_id, external_transaction_id)
    WHERE external_transaction_id IS NOT NULL;
CREATE INDEX idx_reconciliation_results_job_status ON reconciliation_results (reconciliation_job_id, status);

CREATE FUNCTION prevent_reconciliation_result_mutation()
RETURNS TRIGGER AS $$
BEGIN
    RAISE EXCEPTION 'Reconciliation results are append-only';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER reconciliation_results_append_only
    BEFORE UPDATE OR DELETE ON reconciliation_results
    FOR EACH ROW EXECUTE FUNCTION prevent_reconciliation_result_mutation();
