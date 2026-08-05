-- ReconForge is PostgreSQL-only. Business schema begins in later, feature-specific migrations.
CREATE TABLE application_metadata (
    metadata_key VARCHAR(100) PRIMARY KEY,
    metadata_value VARCHAR(255) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

INSERT INTO application_metadata (metadata_key, metadata_value)
VALUES ('schema_baseline', 'V1')
ON CONFLICT (metadata_key) DO NOTHING;

-- Spring Batch metadata is intentionally not initialized by the application in Phase 1.
-- It will be introduced under Flyway control when the first real batch job is implemented.
