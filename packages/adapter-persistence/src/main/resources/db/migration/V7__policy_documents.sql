CREATE TABLE policy_documents (
    policy_id UUID PRIMARY KEY REFERENCES policy_ledger_bindings(policy_id),
    content_type VARCHAR(128) NOT NULL DEFAULT 'application/pdf',
    content BYTEA NOT NULL,
    sha256 VARCHAR(128) NOT NULL,
    generated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT ck_policy_document_content CHECK (octet_length(content) > 0),
    CONSTRAINT ck_policy_document_hash CHECK (sha256 LIKE 'sha256:%')
);

CREATE TRIGGER policy_documents_immutable
    BEFORE UPDATE OR DELETE ON policy_documents
    FOR EACH ROW EXECUTE FUNCTION reject_immutable_row_change();