package com.smartgiclaims.application.payout;

import com.smartgiclaims.domain.ActorRef;
import com.smartgiclaims.domain.PolicyId;
import java.util.Objects;

public record InitiatePayoutInput(PolicyId policyId, ActorRef operator, String idempotencyKey) {
  public InitiatePayoutInput {
    Objects.requireNonNull(policyId, "policyId must not be null");
    Objects.requireNonNull(operator, "operator must not be null");
    Objects.requireNonNull(idempotencyKey, "idempotencyKey must not be null");
    if (idempotencyKey.isBlank()) {
      throw new IllegalArgumentException("idempotencyKey must not be blank");
    }
  }
}
