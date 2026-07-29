package com.smartgiclaims.application.onboarding;

import com.smartgiclaims.application.IdempotencyConflictException;
import com.smartgiclaims.application.port.IdGenerator;
import com.smartgiclaims.application.port.persistence.OnboardingRepository;
import com.smartgiclaims.application.port.persistence.QuoteRepository;
import com.smartgiclaims.domain.OnboardingId;
import java.time.Clock;
import java.util.NoSuchElementException;
import java.util.Objects;

public final class OnboardingService {
  private final QuoteRepository quotes;
  private final OnboardingRepository onboarding;
  private final IdGenerator ids;
  private final Clock clock;

  public OnboardingService(
      QuoteRepository quotes, OnboardingRepository onboarding, IdGenerator ids, Clock clock) {
    this.quotes = Objects.requireNonNull(quotes, "quotes must not be null");
    this.onboarding = Objects.requireNonNull(onboarding, "onboarding must not be null");
    this.ids = Objects.requireNonNull(ids, "ids must not be null");
    this.clock = Objects.requireNonNull(clock, "clock must not be null");
  }

  public Onboarding complete(OnboardingRequest request) {
    Objects.requireNonNull(request, "request must not be null");
    String requestHash = OnboardingRequestFingerprint.sha256(request);
    var existing = onboarding.findByIdempotencyKey(request.idempotencyKey());
    if (existing.isPresent()) {
      Onboarding stored = existing.orElseThrow();
      if (!stored.requestHash().equals(requestHash)) {
        throw new IdempotencyConflictException(request.idempotencyKey());
      }
      return stored;
    }

    var quote =
        quotes
            .findById(request.quoteId())
            .orElseThrow(() -> new NoSuchElementException("quote was not found"));
    if (!quote.policyholder().equals(request.policyholder())) {
      throw new NoSuchElementException("quote was not found");
    }
    if (!clock.instant().isBefore(quote.expiresAt())) {
      throw new IllegalStateException("quote has expired");
    }
    OnboardingId onboardingId = new OnboardingId(ids.nextUuid());
    Onboarding candidate =
        new Onboarding(
            onboardingId,
            request.quoteId(),
            request.policyholder(),
            "PASSED",
            request.consentVersion(),
            request.consentHash(),
            "SUCCEEDED",
            quote.totalPremium(),
            "mock-premium:" + onboardingId.value(),
            request.payoutInstrumentTokenHash(),
            "READY_FOR_POLICY_ISSUANCE",
            request.idempotencyKey(),
            requestHash,
            clock.instant());
    return onboarding.save(candidate);
  }
}
