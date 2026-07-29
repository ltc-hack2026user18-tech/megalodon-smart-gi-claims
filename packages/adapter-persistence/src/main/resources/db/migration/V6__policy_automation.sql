CREATE TABLE policy_automation_state (
    policy_id UUID PRIMARY KEY REFERENCES policy_ledger_bindings(policy_id),
    paused BOOLEAN NOT NULL,
    reason_hash VARCHAR(128) NOT NULL,
    changed_by VARCHAR(512) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT ck_policy_automation_reason CHECK (reason_hash LIKE 'sha256:%')
);