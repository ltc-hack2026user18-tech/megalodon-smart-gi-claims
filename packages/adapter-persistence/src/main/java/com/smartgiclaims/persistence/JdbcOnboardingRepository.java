package com.smartgiclaims.persistence;

import com.smartgiclaims.application.IdempotencyConflictException;
import com.smartgiclaims.application.onboarding.Onboarding;
import com.smartgiclaims.application.port.persistence.OnboardingRepository;
import com.smartgiclaims.domain.ActorRef;
import com.smartgiclaims.domain.Money;
import com.smartgiclaims.domain.OnboardingId;
import com.smartgiclaims.domain.PolicyId;
import com.smartgiclaims.domain.QuoteId;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Currency;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

public final class JdbcOnboardingRepository implements OnboardingRepository {
  private final JdbcClient jdbc;

  public JdbcOnboardingRepository(JdbcClient jdbc) {
    this.jdbc = java.util.Objects.requireNonNull(jdbc, "jdbc must not be null");
  }

  @Override
  public Optional<Onboarding> findByIdempotencyKey(String idempotencyKey) {
    return jdbc.sql("SELECT * FROM onboarding_sessions WHERE idempotency_key = :idempotencyKey")
        .param("idempotencyKey", idempotencyKey)
        .query(JdbcOnboardingRepository::map)
        .optional();
  }

  @Override
  public Optional<Onboarding> findById(OnboardingId onboardingId) {
    return jdbc.sql("SELECT * FROM onboarding_sessions WHERE onboarding_id = :onboardingId")
        .param("onboardingId", onboardingId.value())
        .query(JdbcOnboardingRepository::map)
        .optional();
  }

  @Override
  public Optional<Onboarding> findByIssuedPolicyId(PolicyId policyId) {
    return jdbc.sql("SELECT * FROM onboarding_sessions WHERE issued_policy_id = :policyId")
        .param("policyId", policyId.value())
        .query(JdbcOnboardingRepository::map)
        .optional();
  }

  @Override
  public boolean reservePolicy(OnboardingId onboardingId, PolicyId policyId) {
    return jdbc.sql(
                """
            UPDATE onboarding_sessions
            SET issued_policy_id = :policyId
            WHERE onboarding_id = :onboardingId
              AND (issued_policy_id IS NULL OR issued_policy_id = :policyId)
            """)
            .param("onboardingId", onboardingId.value())
            .param("policyId", policyId.value())
            .update()
        == 1;
  }

  @Override
  public Onboarding save(Onboarding onboarding) {
    jdbc.sql(
            """
            INSERT INTO onboarding_sessions (
                onboarding_id, quote_id, policyholder_ref, kyc_status,
                consent_version, consent_hash, premium_status, premium_currency,
                premium_minor_units, premium_reference, payout_instrument_token_hash,
                state, idempotency_key, request_hash, completed_at
            ) VALUES (
                :onboardingId, :quoteId, :policyholderRef, :kycStatus,
                :consentVersion, :consentHash, :premiumStatus, :premiumCurrency,
                :premiumMinorUnits, :premiumReference, :payoutInstrumentTokenHash,
                :state, :idempotencyKey, :requestHash, :completedAt
            )
            ON CONFLICT (idempotency_key) DO NOTHING
            """)
        .param("onboardingId", onboarding.onboardingId().value())
        .param("quoteId", onboarding.quoteId().value())
        .param("policyholderRef", onboarding.policyholder().value())
        .param("kycStatus", databaseValue(onboarding.kycStatus()))
        .param("consentVersion", onboarding.consentVersion())
        .param("consentHash", onboarding.consentHash())
        .param("premiumStatus", databaseValue(onboarding.premiumStatus()))
        .param("premiumCurrency", onboarding.premium().currency().getCurrencyCode())
        .param("premiumMinorUnits", onboarding.premium().minorUnits())
        .param("premiumReference", onboarding.premiumReference())
        .param("payoutInstrumentTokenHash", onboarding.payoutInstrumentTokenHash())
        .param("state", databaseValue(onboarding.state()))
        .param("idempotencyKey", onboarding.idempotencyKey())
        .param("requestHash", onboarding.requestHash())
        .param("completedAt", onboarding.completedAt().atOffset(ZoneOffset.UTC))
        .update();
    Onboarding stored = findByIdempotencyKey(onboarding.idempotencyKey()).orElseThrow();
    if (!stored.requestHash().equals(onboarding.requestHash())) {
      throw new IdempotencyConflictException(onboarding.idempotencyKey());
    }
    return stored;
  }

  private static Onboarding map(ResultSet resultSet, int rowNumber) throws SQLException {
    return new Onboarding(
        new OnboardingId(resultSet.getObject("onboarding_id", UUID.class)),
        new QuoteId(resultSet.getObject("quote_id", UUID.class)),
        new ActorRef(resultSet.getString("policyholder_ref")),
        applicationValue(resultSet.getString("kyc_status")),
        resultSet.getString("consent_version"),
        resultSet.getString("consent_hash"),
        applicationValue(resultSet.getString("premium_status")),
        new Money(
            Currency.getInstance(resultSet.getString("premium_currency")),
            resultSet.getLong("premium_minor_units")),
        resultSet.getString("premium_reference"),
        resultSet.getString("payout_instrument_token_hash"),
        applicationValue(resultSet.getString("state")),
        resultSet.getString("idempotency_key"),
        resultSet.getString("request_hash"),
        resultSet.getObject("completed_at", OffsetDateTime.class).toInstant());
  }

  private static String databaseValue(String value) {
    return value.toLowerCase(java.util.Locale.ROOT);
  }

  private static String applicationValue(String value) {
    return value.toUpperCase(java.util.Locale.ROOT);
  }
}
