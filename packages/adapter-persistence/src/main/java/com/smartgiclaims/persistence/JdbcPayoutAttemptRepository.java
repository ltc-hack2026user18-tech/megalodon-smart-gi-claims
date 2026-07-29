package com.smartgiclaims.persistence;

import com.smartgiclaims.application.IdempotencyConflictException;
import com.smartgiclaims.application.port.payout.PayoutProviderResult;
import com.smartgiclaims.application.port.payout.PayoutProviderStatus;
import com.smartgiclaims.application.port.persistence.PayoutAttempt;
import com.smartgiclaims.application.port.persistence.PayoutAttemptRepository;
import com.smartgiclaims.application.port.persistence.PayoutAttemptState;
import com.smartgiclaims.application.port.persistence.PreparePayoutAttempt;
import com.smartgiclaims.domain.Money;
import com.smartgiclaims.domain.PayoutId;
import com.smartgiclaims.domain.PolicyId;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Currency;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

public final class JdbcPayoutAttemptRepository implements PayoutAttemptRepository {
  private final JdbcClient jdbc;

  public JdbcPayoutAttemptRepository(JdbcClient jdbc) {
    this.jdbc = java.util.Objects.requireNonNull(jdbc, "jdbc must not be null");
  }

  @Override
  public PayoutAttempt prepare(PreparePayoutAttempt attempt) {
    jdbc.sql(
            """
            INSERT INTO payout_attempts (
                payout_id, policy_id, idempotency_key, request_hash,
                amount_currency, amount_minor_units, provider_status, created_at
            ) VALUES (
                :payoutId, :policyId, :idempotencyKey, :requestHash,
                :amountCurrency, :amountMinorUnits, 'prepared', :createdAt
            )
            ON CONFLICT (idempotency_key) DO NOTHING
            """)
        .param("payoutId", attempt.payoutId().value())
        .param("policyId", attempt.policyId().value())
        .param("idempotencyKey", attempt.idempotencyKey())
        .param("requestHash", attempt.requestHash())
        .param("amountCurrency", attempt.amount().currency().getCurrencyCode())
        .param("amountMinorUnits", attempt.amount().minorUnits())
        .param("createdAt", attempt.createdAt().atOffset(ZoneOffset.UTC))
        .update();
    PayoutAttempt stored = findByIdempotencyKey(attempt.idempotencyKey()).orElseThrow();
    if (!stored.policyId().equals(attempt.policyId())
        || !stored.requestHash().equals(attempt.requestHash())
        || !stored.amount().equals(attempt.amount())) {
      throw new IdempotencyConflictException(attempt.idempotencyKey());
    }
    return stored;
  }

  @Override
  public PayoutAttempt recordProviderResult(PayoutId payoutId, PayoutProviderResult result) {
    if (!payoutId.equals(result.payoutId())) {
      throw new IllegalArgumentException("provider result payout ID does not match attempt");
    }
    PayoutAttemptState targetState = state(result.status());
    int updated =
        jdbc.sql(
                """
                UPDATE payout_attempts
                SET provider_status = :providerStatus,
                    provider_reference = :providerReference,
                    completed_at = :completedAt
                WHERE payout_id = :payoutId AND provider_status = 'prepared'
                """)
            .param("providerStatus", targetState.name().toLowerCase(Locale.ROOT))
            .param("providerReference", result.providerReference())
            .param("completedAt", result.completedAt().atOffset(ZoneOffset.UTC))
            .param("payoutId", payoutId.value())
            .update();
    PayoutAttempt stored = find(payoutId);
    if (updated == 0
        && (stored.state() != targetState
            || !stored.providerReference().equals(Optional.of(result.providerReference())))) {
      throw new IllegalStateException("payout attempt already has a different provider result");
    }
    return stored;
  }

  @Override
  public Optional<PayoutAttempt> findByIdempotencyKey(String idempotencyKey) {
    return jdbc.sql("SELECT * FROM payout_attempts WHERE idempotency_key = :idempotencyKey")
        .param("idempotencyKey", idempotencyKey)
        .query(JdbcPayoutAttemptRepository::map)
        .optional();
  }

  private PayoutAttempt find(PayoutId payoutId) {
    return jdbc.sql("SELECT * FROM payout_attempts WHERE payout_id = :payoutId")
        .param("payoutId", payoutId.value())
        .query(JdbcPayoutAttemptRepository::map)
        .single();
  }

  private static PayoutAttempt map(ResultSet resultSet, int rowNumber) throws SQLException {
    OffsetDateTime completedAt = resultSet.getObject("completed_at", OffsetDateTime.class);
    return new PayoutAttempt(
        new PayoutId(resultSet.getObject("payout_id", UUID.class)),
        new PolicyId(resultSet.getObject("policy_id", UUID.class)),
        resultSet.getString("idempotency_key"),
        resultSet.getString("request_hash"),
        new Money(
            Currency.getInstance(resultSet.getString("amount_currency")),
            resultSet.getLong("amount_minor_units")),
        PayoutAttemptState.valueOf(resultSet.getString("provider_status").toUpperCase(Locale.ROOT)),
        Optional.ofNullable(resultSet.getString("provider_reference")),
        resultSet.getObject("created_at", OffsetDateTime.class).toInstant(),
        Optional.ofNullable(completedAt).map(OffsetDateTime::toInstant));
  }

  private static PayoutAttemptState state(PayoutProviderStatus status) {
    return switch (status) {
      case SUCCEEDED -> PayoutAttemptState.SUCCEEDED;
      case FAILED -> PayoutAttemptState.FAILED;
      case UNKNOWN -> PayoutAttemptState.UNKNOWN;
    };
  }
}
