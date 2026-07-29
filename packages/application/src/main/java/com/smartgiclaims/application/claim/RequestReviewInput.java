package com.smartgiclaims.application.claim;

import com.smartgiclaims.domain.ActorRef;
import com.smartgiclaims.domain.PolicyId;
import java.util.Objects;

public record RequestReviewInput(
    PolicyId policyId, ActorRef policyholder, String reasonHash, String idempotencyKey) {
  public RequestReviewInput {
    Objects.requireNonNull(policyId, "policyId must not be null");
    Objects.requireNonNull(policyholder, "policyholder must not be null");
    reasonHash = requireText(reasonHash, "reasonHash");
    idempotencyKey = requireText(idempotencyKey, "idempotencyKey");
  }

  private static String requireText(String value, String name) {
    Objects.requireNonNull(value, name + " must not be null");
    if (value.isBlank()) {
      throw new IllegalArgumentException(name + " must not be blank");
    }
    return value;
  }
}
