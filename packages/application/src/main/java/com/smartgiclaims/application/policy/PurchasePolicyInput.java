package com.smartgiclaims.application.policy;

import com.smartgiclaims.domain.ActorRef;
import com.smartgiclaims.domain.OnboardingId;
import com.smartgiclaims.domain.PolicyId;
import java.util.Objects;

public record PurchasePolicyInput(
    OnboardingId onboardingId,
    PolicyId policyId,
    ActorRef issuer,
    ActorRef policyholder,
    String idempotencyKey) {
  public PurchasePolicyInput {
    Objects.requireNonNull(onboardingId, "onboardingId must not be null");
    Objects.requireNonNull(policyId, "policyId must not be null");
    Objects.requireNonNull(issuer, "issuer must not be null");
    Objects.requireNonNull(policyholder, "policyholder must not be null");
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
