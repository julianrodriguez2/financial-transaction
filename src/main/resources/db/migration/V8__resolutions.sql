CREATE TABLE resolutions (
    id UUID PRIMARY KEY,
    reconciliation_result_id UUID NOT NULL UNIQUE REFERENCES reconciliation_results (id) ON DELETE RESTRICT,
    reconciliation_job_id UUID NOT NULL REFERENCES reconciliation_jobs (id) ON DELETE RESTRICT,
    status VARCHAR(30) NOT NULL,
    manual_internal_transaction_id UUID NULL REFERENCES transactions (id) ON DELETE RESTRICT,
    manual_external_transaction_id UUID NULL REFERENCES transactions (id) ON DELETE RESTRICT,
    resolution_note VARCHAR(1000) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    resolved_at TIMESTAMPTZ NULL,
    CONSTRAINT chk_resolutions_status CHECK (status IN ('MANUALLY_LINKED', 'RESOLVED')),
    CONSTRAINT chk_resolutions_note_length CHECK (char_length(resolution_note) BETWEEN 1 AND 1000),
    CONSTRAINT chk_resolutions_manual_pair CHECK (
        (manual_internal_transaction_id IS NULL AND manual_external_transaction_id IS NULL)
        OR (manual_internal_transaction_id IS NOT NULL AND manual_external_transaction_id IS NOT NULL)
    )
);

CREATE UNIQUE INDEX uq_resolutions_manual_internal_per_run
    ON resolutions (reconciliation_job_id, manual_internal_transaction_id)
    WHERE manual_internal_transaction_id IS NOT NULL;
CREATE UNIQUE INDEX uq_resolutions_manual_external_per_run
    ON resolutions (reconciliation_job_id, manual_external_transaction_id)
    WHERE manual_external_transaction_id IS NOT NULL;
CREATE INDEX idx_resolutions_status_updated ON resolutions (status, updated_at DESC);
CREATE INDEX idx_resolutions_job_status ON resolutions (reconciliation_job_id, status);

CREATE TABLE resolution_history (
    id UUID PRIMARY KEY,
    resolution_id UUID NOT NULL REFERENCES resolutions (id) ON DELETE RESTRICT,
    reconciliation_result_id UUID NOT NULL REFERENCES reconciliation_results (id) ON DELETE RESTRICT,
    event_type VARCHAR(30) NOT NULL,
    status VARCHAR(30) NOT NULL,
    actor_id UUID NOT NULL REFERENCES users (id) ON DELETE RESTRICT,
    note VARCHAR(1000) NOT NULL,
    resolution_version BIGINT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_resolution_history_event_type CHECK (event_type IN ('MANUAL_LINKED', 'RESOLVED')),
    CONSTRAINT chk_resolution_history_status CHECK (status IN ('MANUALLY_LINKED', 'RESOLVED')),
    CONSTRAINT chk_resolution_history_note_length CHECK (char_length(note) BETWEEN 1 AND 1000),
    CONSTRAINT chk_resolution_history_version CHECK (resolution_version >= 0)
);

CREATE INDEX idx_resolution_history_result_created
    ON resolution_history (reconciliation_result_id, created_at ASC);
CREATE INDEX idx_resolution_history_resolution_created
    ON resolution_history (resolution_id, created_at ASC);

CREATE FUNCTION prevent_resolution_history_mutation()
RETURNS TRIGGER AS $$
BEGIN
    RAISE EXCEPTION 'resolution_history is append-only';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER resolution_history_append_only
    BEFORE UPDATE OR DELETE ON resolution_history
    FOR EACH ROW EXECUTE FUNCTION prevent_resolution_history_mutation();
