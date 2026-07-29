ALTER TABLE policy_ledger_bindings
    ADD COLUMN policyholder_ref VARCHAR(512);

UPDATE policy_ledger_bindings
SET policyholder_ref = 'system:legacy-unknown'
WHERE policyholder_ref IS NULL;

ALTER TABLE policy_ledger_bindings
    ALTER COLUMN policyholder_ref SET NOT NULL;

CREATE INDEX ix_policy_ledger_bindings_policyholder
    ON policy_ledger_bindings (policyholder_ref, bound_at DESC);