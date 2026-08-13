-- PostgreSQL CHAR(n) is reported as bpchar and Hibernate maps Java String
-- fields as VARCHAR. Constraints retain the exact checksum/key/currency rules;
-- VARCHAR avoids false schema-validation failures while preserving all data.
ALTER TABLE imported_files
    ALTER COLUMN checksum TYPE VARCHAR(64);

ALTER TABLE transactions
    ALTER COLUMN currency TYPE VARCHAR(3),
    ALTER COLUMN duplicate_fingerprint TYPE VARCHAR(64);

ALTER TABLE reconciliation_results
    ALTER COLUMN result_key TYPE VARCHAR(64);
