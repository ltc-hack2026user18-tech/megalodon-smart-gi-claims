CREATE TABLE onboarding_sessions (
    onboarding_id UUID PRIMARY KEY,
    quote_id UUID NOT NULL REFERENCES quotes(quote_id),
    policyholder_ref VARCHAR(512) NOT NULL,
    kyc_status VARCHAR(32) NOT NULL,
    consent_version VARCHAR(128) NOT NULL,
    consent_hash VARCHAR(128) NOT NULL,
    premium_status VARCHAR(32) NOT NULL,
    premium_currency CHAR(3) NOT NULL,
    premium_minor_units BIGINT NOT NULL,
    premium_reference VARCHAR(256) NOT NULL,
    payout_instrument_token_hash VARCHAR(128) NOT NULL,
    state VARCHAR(64) NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL UNIQUE,
    request_hash VARCHAR(128) NOT NULL,
    completed_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT ck_onboarding_status CHECK (
        kyc_status = 'passed'
        AND premium_status = 'succeeded'
        AND state = 'ready_for_policy_issuance'
    ),
    CONSTRAINT ck_onboarding_premium CHECK (premium_minor_units > 0),
    CONSTRAINT ck_onboarding_hashes CHECK (
        consent_hash LIKE 'sha256:%'
        AND payout_instrument_token_hash LIKE 'sha256:%'
    )
);

CREATE INDEX ix_onboarding_policyholder
    ON onboarding_sessions (policyholder_ref, completed_at DESC);