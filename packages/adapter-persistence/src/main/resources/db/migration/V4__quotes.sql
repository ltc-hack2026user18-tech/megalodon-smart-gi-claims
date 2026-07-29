CREATE TABLE quotes (
    quote_id UUID PRIMARY KEY,
    policyholder_ref VARCHAR(512) NOT NULL,
    product_version VARCHAR(128) NOT NULL,
    location_bucket VARCHAR(256) NOT NULL,
    cover_starts_at TIMESTAMPTZ NOT NULL,
    cover_ends_at TIMESTAMPTZ NOT NULL,
    benefit_currency CHAR(3) NOT NULL,
    benefit_minor_units BIGINT NOT NULL,
    weekly_rate_basis_points INTEGER NOT NULL,
    coverage_blocks INTEGER NOT NULL,
    base_premium_minor_units BIGINT NOT NULL,
    tax_minor_units BIGINT NOT NULL,
    total_premium_minor_units BIGINT NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL UNIQUE,
    request_hash VARCHAR(128) NOT NULL,
    quoted_at TIMESTAMPTZ NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT ck_quote_cover_window CHECK (cover_starts_at < cover_ends_at),
    CONSTRAINT ck_quote_benefit CHECK (benefit_minor_units > 0),
    CONSTRAINT ck_quote_pricing CHECK (
        weekly_rate_basis_points > 0
        AND coverage_blocks > 0
        AND base_premium_minor_units > 0
        AND tax_minor_units >= 0
        AND total_premium_minor_units = base_premium_minor_units + tax_minor_units
    ),
    CONSTRAINT ck_quote_expiry CHECK (quoted_at < expires_at)
);

CREATE INDEX ix_quotes_policyholder
    ON quotes (policyholder_ref, quoted_at DESC);