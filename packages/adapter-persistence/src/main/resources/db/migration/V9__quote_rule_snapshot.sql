ALTER TABLE quotes
    ADD COLUMN product_display_name VARCHAR(160) NOT NULL DEFAULT 'Weather Income Shield',
    ADD COLUMN rule_version VARCHAR(128) NOT NULL DEFAULT 'rainfall-at-or-above@1',
    ADD COLUMN trigger_type VARCHAR(64) NOT NULL DEFAULT 'RAINFALL_AT_OR_ABOVE',
    ADD COLUMN trigger_unit VARCHAR(32) NOT NULL DEFAULT 'mm',
    ADD COLUMN trigger_threshold INTEGER NOT NULL DEFAULT 50,
    ADD COLUMN basis_risk_notice VARCHAR(512) NOT NULL
        DEFAULT 'Payment follows the configured rainfall event, so actual loss may differ.',
    ADD CONSTRAINT ck_quote_trigger_threshold CHECK (trigger_threshold >= 0);

ALTER TABLE quotes
    ALTER COLUMN product_display_name DROP DEFAULT,
    ALTER COLUMN rule_version DROP DEFAULT,
    ALTER COLUMN trigger_type DROP DEFAULT,
    ALTER COLUMN trigger_unit DROP DEFAULT,
    ALTER COLUMN trigger_threshold DROP DEFAULT,
    ALTER COLUMN basis_risk_notice DROP DEFAULT;