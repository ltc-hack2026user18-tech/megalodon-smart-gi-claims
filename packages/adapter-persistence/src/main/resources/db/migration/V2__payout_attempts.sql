CREATE TABLE payout_attempts (
    payout_id UUID PRIMARY KEY,
    policy_id UUID NOT NULL REFERENCES policy_ledger_bindings(policy_id),
    idempotency_key VARCHAR(160) NOT NULL UNIQUE,
    request_hash VARCHAR(128) NOT NULL,
    amount_currency CHAR(3) NOT NULL,
    amount_minor_units BIGINT NOT NULL CHECK (amount_minor_units > 0),
    provider_status VARCHAR(32) NOT NULL,
    provider_reference VARCHAR(255),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    completed_at TIMESTAMP WITH TIME ZONE,
    CONSTRAINT payout_attempt_status_chk
        CHECK (provider_status IN ('prepared', 'succeeded', 'failed', 'unknown')),
    CONSTRAINT payout_attempt_completion_chk
        CHECK (
            (provider_status = 'prepared' AND completed_at IS NULL)
            OR
            (provider_status <> 'prepared' AND completed_at IS NOT NULL)
        )
);

CREATE INDEX idx_payout_attempt_policy_created
    ON payout_attempts (policy_id, created_at DESC);