ALTER TABLE ledger_operations
    ADD COLUMN actor_ref VARCHAR(512),
    ADD COLUMN payout_id UUID;

UPDATE ledger_operations
SET actor_ref = 'system:legacy-recovery'
WHERE actor_ref IS NULL;

ALTER TABLE ledger_operations
    ALTER COLUMN actor_ref SET NOT NULL;

CREATE UNIQUE INDEX uq_ledger_operations_ledger_ref
    ON ledger_operations (ledger_backend, ledger_operation_ref)
    WHERE ledger_operation_ref IS NOT NULL;

CREATE TABLE ledger_checkpoints (
    consumer_name VARCHAR(128) NOT NULL,
    ledger_backend VARCHAR(16) NOT NULL,
    cursor_value VARCHAR(256) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (consumer_name, ledger_backend),
    CONSTRAINT ck_ledger_checkpoint_backend
        CHECK (ledger_backend IN ('mock', 'canton', 'gcul'))
);