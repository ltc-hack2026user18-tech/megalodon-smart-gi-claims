ALTER TABLE onboarding_sessions
    ADD COLUMN issued_policy_id UUID UNIQUE;