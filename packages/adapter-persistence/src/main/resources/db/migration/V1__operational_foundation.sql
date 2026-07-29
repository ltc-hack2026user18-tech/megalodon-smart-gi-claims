CREATE TABLE policy_ledger_bindings (
    policy_id UUID PRIMARY KEY,
    ledger_backend VARCHAR(16) NOT NULL,
    ledger_network VARCHAR(128) NOT NULL,
    ledger_policy_ref VARCHAR(512) NOT NULL,
    contract_schema_version VARCHAR(64) NOT NULL,
    bound_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT ck_policy_ledger_backend
        CHECK (ledger_backend IN ('mock', 'canton', 'gcul')),
    CONSTRAINT uq_policy_ledger_reference
        UNIQUE (ledger_backend, ledger_network, ledger_policy_ref)
);

CREATE TABLE ledger_operations (
    operation_id UUID PRIMARY KEY,
    policy_id UUID NOT NULL,
    operation_type VARCHAR(32) NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    request_hash VARCHAR(128) NOT NULL,
    ledger_backend VARCHAR(16) NOT NULL,
    ledger_operation_ref VARCHAR(512),
    status VARCHAR(16) NOT NULL,
    attempt_count INTEGER NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ,
    result_code VARCHAR(64),
    result_hash VARCHAR(128),
    created_at TIMESTAMPTZ NOT NULL,
    finalized_at TIMESTAMPTZ,
    CONSTRAINT ck_ledger_operation_type
        CHECK (operation_type IN (
            'issue_policy',
            'submit_observation',
            'request_review',
            'submit_review_decision',
            'record_settlement'
        )),
    CONSTRAINT ck_ledger_operation_backend
        CHECK (ledger_backend IN ('mock', 'canton', 'gcul')),
    CONSTRAINT ck_ledger_operation_status
        CHECK (status IN ('prepared', 'submitted', 'finalized', 'rejected', 'unknown')),
    CONSTRAINT ck_ledger_operation_attempt_count
        CHECK (attempt_count >= 0),
    CONSTRAINT ck_ledger_operation_finalized_at
        CHECK (
            (status IN ('finalized', 'rejected') AND finalized_at IS NOT NULL)
            OR (status NOT IN ('finalized', 'rejected'))
        ),
    CONSTRAINT uq_ledger_operation_idempotency
        UNIQUE (operation_type, idempotency_key)
);

CREATE INDEX ix_ledger_operations_reconciliation
    ON ledger_operations (status, next_attempt_at, created_at)
    WHERE status IN ('prepared', 'submitted', 'unknown');

CREATE INDEX ix_ledger_operations_policy
    ON ledger_operations (policy_id, created_at);

CREATE TABLE outbox_events (
    event_id UUID PRIMARY KEY,
    aggregate_type VARCHAR(64) NOT NULL,
    aggregate_id UUID NOT NULL,
    event_type VARCHAR(128) NOT NULL,
    payload JSONB NOT NULL,
    headers JSONB NOT NULL DEFAULT '{}'::JSONB,
    created_at TIMESTAMPTZ NOT NULL,
    published_at TIMESTAMPTZ,
    attempt_count INTEGER NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ,
    CONSTRAINT ck_outbox_attempt_count CHECK (attempt_count >= 0)
);

CREATE INDEX ix_outbox_events_pending
    ON outbox_events (next_attempt_at, created_at)
    WHERE published_at IS NULL;

CREATE TABLE audit_events (
    event_id UUID PRIMARY KEY,
    occurred_at TIMESTAMPTZ NOT NULL,
    correlation_id VARCHAR(128) NOT NULL,
    actor_type VARCHAR(64) NOT NULL,
    actor_id VARCHAR(128) NOT NULL,
    action VARCHAR(128) NOT NULL,
    entity_type VARCHAR(64) NOT NULL,
    entity_id UUID NOT NULL,
    before_state VARCHAR(64),
    after_state VARCHAR(64),
    reason_code VARCHAR(64),
    request_hash VARCHAR(128),
    ledger_backend VARCHAR(16),
    ledger_operation_ref VARCHAR(512),
    payout_attempt_ref VARCHAR(256),
    outcome VARCHAR(64) NOT NULL,
    details JSONB NOT NULL DEFAULT '{}'::JSONB,
    CONSTRAINT ck_audit_ledger_backend
        CHECK (ledger_backend IS NULL OR ledger_backend IN ('mock', 'canton', 'gcul'))
);

CREATE INDEX ix_audit_events_entity
    ON audit_events (entity_type, entity_id, occurred_at);

CREATE INDEX ix_audit_events_correlation
    ON audit_events (correlation_id, occurred_at);

CREATE FUNCTION reject_immutable_row_change()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    RAISE EXCEPTION '% rows are immutable', TG_TABLE_NAME
        USING ERRCODE = '55000';
END;
$$;

CREATE TRIGGER policy_ledger_bindings_immutable
    BEFORE UPDATE OR DELETE ON policy_ledger_bindings
    FOR EACH ROW EXECUTE FUNCTION reject_immutable_row_change();

CREATE TRIGGER audit_events_immutable
    BEFORE UPDATE OR DELETE ON audit_events
    FOR EACH ROW EXECUTE FUNCTION reject_immutable_row_change();