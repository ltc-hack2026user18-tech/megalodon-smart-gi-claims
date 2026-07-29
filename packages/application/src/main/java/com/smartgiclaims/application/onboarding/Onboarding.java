package com.smartgiclaims.application.onboarding;

import com.smartgiclaims.domain.ActorRef;
import com.smartgiclaims.domain.Money;
import com.smartgiclaims.domain.OnboardingId;
import com.smartgiclaims.domain.QuoteId;
import java.time.Instant;
import java.util.Objects;

public record Onboarding(
    OnboardingId onboardingId,
    QuoteId quoteId,
    ActorRef policyholder,
    String kycStatus,
    String consentVersion,
    String consentHash,
    String premiumStatus,
    Money premium,
    String premiumReference,
    String payoutInstrumentTokenHash,
    String state,
    String idempotencyKey,
    String requestHash,
    Instant completedAt) {
  public Onboarding {
    Objects.requireNonNull(onboardingId, "onboardingId must not be null");
    Objects.requireNonNull(quoteId, "quoteId must not be null");
    Objects.requireNonNull(policyholder, "policyholder must not be null");
    kycStatus = requireText(kycStatus, "kycStatus");
    consentVersion = requireText(consentVersion, "consentVersion");
    consentHash = requireText(consentHash, "consentHash");
    premiumStatus = requireText(premiumStatus, "premiumStatus");
    Objects.requireNonNull(premium, "premium must not be null");
    premiumReference = requireText(premiumReference, "premiumReference");
    payoutInstrumentTokenHash = requireText(payoutInstrumentTokenHash, "payoutInstrumentTokenHash");
    state = requireText(state, "state");
    idempotencyKey = requireText(idempotencyKey, "idempotencyKey");
    requestHash = requireText(requestHash, "requestHash");
    Objects.requireNonNull(completedAt, "completedAt must not be null");
  }

  private static String requireText(String value, String name) {
    Objects.requireNonNull(value, name + " must not be null");
    if (value.isBlank()) {
      throw new IllegalArgumentException(name + " must not be blank");
    }
    return value;
  }
}
