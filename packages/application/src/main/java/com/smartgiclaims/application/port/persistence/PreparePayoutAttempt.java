package com.smartgiclaims.application.port.persistence;

import com.smartgiclaims.domain.Money;
import com.smartgiclaims.domain.PayoutId;
import com.smartgiclaims.domain.PolicyId;
import java.time.Instant;
import java.util.Objects;

public record PreparePayoutAttempt(
    PayoutId payoutId,
    PolicyId policyId,
    String idempotencyKey,
    String requestHash,
    Money amount,
    Instant createdAt) {
  public PreparePayoutAttempt {
    Objects.requireNonNull(payoutId, "payoutId must not be null");
    Objects.requireNonNull(policyId, "policyId must not be null");
    idempotencyKey = requireText(idempotencyKey, "idempotencyKey");
    requestHash = requireText(requestHash, "requestHash");
    Objects.requireNonNull(amount, "amount must not be null");
    Objects.requireNonNull(createdAt, "createdAt must not be null");
  }

  private static String requireText(String value, String name) {
    Objects.requireNonNull(value, name + " must not be null");
    if (value.isBlank()) {
      throw new IllegalArgumentException(name + " must not be blank");
    }
    return value;
  }
}
