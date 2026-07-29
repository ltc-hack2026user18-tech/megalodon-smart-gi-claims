package com.smartgiclaims.application.port.payout;

import com.smartgiclaims.domain.Money;
import com.smartgiclaims.domain.PayoutId;
import com.smartgiclaims.domain.PolicyId;
import java.util.Objects;

public record PayoutInstruction(
    PayoutId payoutId, PolicyId policyId, Money amount, String idempotencyKey) {
  public PayoutInstruction {
    Objects.requireNonNull(payoutId, "payoutId must not be null");
    Objects.requireNonNull(policyId, "policyId must not be null");
    Objects.requireNonNull(amount, "amount must not be null");
    Objects.requireNonNull(idempotencyKey, "idempotencyKey must not be null");
    if (idempotencyKey.isBlank()) {
      throw new IllegalArgumentException("idempotencyKey must not be blank");
    }
  }
}
