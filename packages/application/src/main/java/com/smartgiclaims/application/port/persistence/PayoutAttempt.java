package com.smartgiclaims.application.port.persistence;

import com.smartgiclaims.domain.Money;
import com.smartgiclaims.domain.PayoutId;
import com.smartgiclaims.domain.PolicyId;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

public record PayoutAttempt(
    PayoutId payoutId,
    PolicyId policyId,
    String idempotencyKey,
    String requestHash,
    Money amount,
    PayoutAttemptState state,
    Optional<String> providerReference,
    Instant createdAt,
    Optional<Instant> completedAt) {
  public PayoutAttempt {
    Objects.requireNonNull(payoutId, "payoutId must not be null");
    Objects.requireNonNull(policyId, "policyId must not be null");
    Objects.requireNonNull(idempotencyKey, "idempotencyKey must not be null");
    Objects.requireNonNull(requestHash, "requestHash must not be null");
    Objects.requireNonNull(amount, "amount must not be null");
    Objects.requireNonNull(state, "state must not be null");
    providerReference = Objects.requireNonNull(providerReference, "providerReference");
    Objects.requireNonNull(createdAt, "createdAt must not be null");
    completedAt = Objects.requireNonNull(completedAt, "completedAt");
  }
}
