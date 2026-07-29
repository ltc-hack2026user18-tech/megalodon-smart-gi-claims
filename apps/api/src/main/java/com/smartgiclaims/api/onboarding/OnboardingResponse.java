package com.smartgiclaims.api.onboarding;

import com.smartgiclaims.application.onboarding.Onboarding;
import java.time.Instant;
import java.util.UUID;

record OnboardingResponse(
    UUID onboardingId,
    UUID quoteId,
    String kycStatus,
    String consentVersion,
    String premiumStatus,
    String premiumCurrency,
    long premiumMinorUnits,
    String premiumReference,
    String state,
    Instant completedAt) {
  static OnboardingResponse from(Onboarding onboarding) {
    return new OnboardingResponse(
        onboarding.onboardingId().value(),
        onboarding.quoteId().value(),
        onboarding.kycStatus(),
        onboarding.consentVersion(),
        onboarding.premiumStatus(),
        onboarding.premium().currency().getCurrencyCode(),
        onboarding.premium().minorUnits(),
        onboarding.premiumReference(),
        onboarding.state(),
        onboarding.completedAt());
  }
}
