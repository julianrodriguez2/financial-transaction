CREATE TABLE matching_rules (
    id UUID PRIMARY KEY,
    rule_key UUID NOT NULL,
    name VARCHAR(100) NOT NULL,
    rule_version INTEGER NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    date_tolerance_days INTEGER NOT NULL,
    amount_tolerance NUMERIC(19,4) NOT NULL,
    id_weight NUMERIC(5,2) NOT NULL,
    reference_weight NUMERIC(5,2) NOT NULL,
    amount_weight NUMERIC(5,2) NOT NULL,
    date_weight NUMERIC(5,2) NOT NULL,
    probable_threshold NUMERIC(5,2) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_matching_rules_key_version UNIQUE (rule_key, rule_version),
    CONSTRAINT chk_matching_rules_version CHECK (rule_version > 0),
    CONSTRAINT chk_matching_rules_date_tolerance CHECK (date_tolerance_days >= 0 AND date_tolerance_days <= 365),
    CONSTRAINT chk_matching_rules_amount_tolerance CHECK (amount_tolerance >= 0 AND amount_tolerance = round(amount_tolerance, 4)),
    CONSTRAINT chk_matching_rules_weights CHECK (
        id_weight >= 0 AND reference_weight >= 0 AND amount_weight >= 0 AND date_weight >= 0
        AND id_weight <= 100 AND reference_weight <= 100 AND amount_weight <= 100 AND date_weight <= 100
        AND id_weight + reference_weight + amount_weight + date_weight = 100
    ),
    CONSTRAINT chk_matching_rules_threshold CHECK (probable_threshold > 0 AND probable_threshold <= 100)
);

CREATE UNIQUE INDEX uq_matching_rules_active_name
    ON matching_rules (lower(name))
    WHERE enabled;
CREATE INDEX idx_matching_rules_enabled_created ON matching_rules (enabled, created_at DESC);

CREATE TABLE matching_rule_snapshots (
    id UUID PRIMARY KEY,
    matching_rule_id UUID NOT NULL REFERENCES matching_rules (id) ON DELETE RESTRICT,
    rule_key UUID NOT NULL,
    rule_version INTEGER NOT NULL,
    configuration JSONB NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_matching_rule_snapshots_key_version UNIQUE (rule_key, rule_version),
    CONSTRAINT chk_matching_rule_snapshot_configuration CHECK (jsonb_typeof(configuration) = 'object')
);

CREATE INDEX idx_matching_rule_snapshots_rule ON matching_rule_snapshots (matching_rule_id);

CREATE FUNCTION prevent_matching_rule_snapshot_change()
RETURNS TRIGGER AS $$
BEGIN
    RAISE EXCEPTION 'matching rule snapshots are append-only';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER matching_rule_snapshots_append_only
BEFORE UPDATE OR DELETE ON matching_rule_snapshots
FOR EACH ROW EXECUTE FUNCTION prevent_matching_rule_snapshot_change();
