package com.smartgiclaims.application.onboarding;

import com.smartgiclaims.domain.ActorRef;
import com.smartgiclaims.domain.QuoteId;
import java.util.Objects;

public record OnboardingRequest(
    QuoteId quoteId,
    ActorRef policyholder,
    String consentVersion,
    String consentHash,
    String payoutInstrumentTokenHash,
    String idempotencyKey) {
  public OnboardingRequest {
    Objects.requireNonNull(quoteId, "quoteId must not be null");
    Objects.requireNonNull(policyholder, "policyholder must not be null");
    consentVersion = requireText(consentVersion, "consentVersion");
    consentHash = requireHash(consentHash, "consentHash");
    payoutInstrumentTokenHash = requireHash(payoutInstrumentTokenHash, "payoutInstrumentTokenHash");
    idempotencyKey = requireText(idempotencyKey, "idempotencyKey");
  }

  private static String requireHash(String value, String name) {
    value = requireText(value, name);
    if (!value.startsWith("sha256:")) {
      throw new IllegalArgumentException(name + " must be a SHA-256 reference");
    }
    return value;
  }

  private static String requireText(String value, String name) {
    Objects.requireNonNull(value, name + " must not be null");
    if (value.isBlank()) {
      throw new IllegalArgumentException(name + " must not be blank");
    }
    return value;
  }
}
