package com.smartgiclaims.application.onboarding;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.smartgiclaims.application.IdempotencyConflictException;
import com.smartgiclaims.application.port.persistence.OnboardingRepository;
import com.smartgiclaims.application.port.persistence.QuoteRepository;
import com.smartgiclaims.application.product.TriggerType;
import com.smartgiclaims.application.quote.Quote;
import com.smartgiclaims.domain.ActorRef;
import com.smartgiclaims.domain.CoverWindow;
import com.smartgiclaims.domain.Money;
import com.smartgiclaims.domain.OnboardingId;
import com.smartgiclaims.domain.PolicyId;
import com.smartgiclaims.domain.QuoteId;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OnboardingServiceTest {
  private static final Instant NOW = Instant.parse("2026-07-27T00:00:00Z");
  private static final ActorRef POLICYHOLDER = new ActorRef("customer:onboarding");
  private static final QuoteId QUOTE_ID =
      new QuoteId(UUID.fromString("00000000-0000-0000-0000-000000000100"));

  @Test
  void completesPrivacySafeSyntheticOnboardingAndExactReplay() {
    InMemoryOnboarding onboarding = new InMemoryOnboarding();
    OnboardingService service = service(quote(NOW.plusSeconds(900)), onboarding);
    OnboardingRequest request = request("onboarding-1", "sha256:instrument-one");

    Onboarding first = service.complete(request);
    Onboarding replay = service.complete(request);

    assertSame(first, replay);
    assertEquals("PASSED", first.kycStatus());
    assertEquals("SUCCEEDED", first.premiumStatus());
    assertEquals(Money.inr(82_600), first.premium());
    assertEquals("READY_FOR_POLICY_ISSUANCE", first.state());
    assertEquals("sha256:instrument-one", first.payoutInstrumentTokenHash());
  }

  @Test
  void rejectsChangedReplayWrongOwnerAndExpiredQuote() {
    OnboardingService service = service(quote(NOW.plusSeconds(900)), new InMemoryOnboarding());
    service.complete(request("onboarding-1", "sha256:instrument-one"));

    assertThrows(
        IdempotencyConflictException.class,
        () -> service.complete(request("onboarding-1", "sha256:instrument-two")));
    OnboardingRequest wrongOwner =
        new OnboardingRequest(
            QUOTE_ID,
            new ActorRef("customer:other"),
            "consent-v1",
            "sha256:consent",
            "sha256:instrument",
            "wrong-owner");
    assertThrows(NoSuchElementException.class, () -> service.complete(wrongOwner));
    assertThrows(
        IllegalStateException.class,
        () ->
            service(quote(NOW), new InMemoryOnboarding()).complete(request("expired", "sha256:x")));
  }

  private static OnboardingService service(Quote quote, OnboardingRepository onboarding) {
    return new OnboardingService(
        new SingleQuoteRepository(quote),
        onboarding,
        () -> UUID.fromString("00000000-0000-0000-0000-000000000200"),
        Clock.fixed(NOW, ZoneOffset.UTC));
  }

  private static OnboardingRequest request(String idempotencyKey, String instrumentHash) {
    return new OnboardingRequest(
        QUOTE_ID, POLICYHOLDER, "consent-v1", "sha256:consent", instrumentHash, idempotencyKey);
  }

  private static Quote quote(Instant expiresAt) {
    return new Quote(
        QUOTE_ID,
        POLICYHOLDER,
        "weather-income-shield@1",
        "Weather Income Shield",
        "rainfall-at-or-above@1",
        TriggerType.RAINFALL_AT_OR_ABOVE,
        "mm",
        50,
        "Payment follows the configured rainfall event, so actual loss may differ.",
        "location:blr-zone-1",
        new CoverWindow(NOW.plusSeconds(60), NOW.plusSeconds(604_860)),
        Money.inr(1_000_000),
        350,
        2,
        Money.inr(70_000),
        Money.inr(12_600),
        Money.inr(82_600),
        "quote-1",
        "sha256:quote",
        NOW.minusSeconds(60),
        expiresAt);
  }

  private record SingleQuoteRepository(Quote quote) implements QuoteRepository {
    @Override
    public Optional<Quote> findByIdempotencyKey(String idempotencyKey) {
      return Optional.of(quote).filter(value -> value.idempotencyKey().equals(idempotencyKey));
    }

    @Override
    public Optional<Quote> findById(QuoteId quoteId) {
      return Optional.of(quote).filter(value -> value.quoteId().equals(quoteId));
    }

    @Override
    public Quote save(Quote value) {
      throw new UnsupportedOperationException();
    }
  }

  private static final class InMemoryOnboarding implements OnboardingRepository {
    private Onboarding value;
    private PolicyId policyId;

    @Override
    public Optional<Onboarding> findByIdempotencyKey(String idempotencyKey) {
      return Optional.ofNullable(value)
          .filter(onboarding -> onboarding.idempotencyKey().equals(idempotencyKey));
    }

    @Override
    public Optional<Onboarding> findById(OnboardingId onboardingId) {
      return Optional.ofNullable(value)
          .filter(onboarding -> onboarding.onboardingId().equals(onboardingId));
    }

    @Override
    public Optional<Onboarding> findByIssuedPolicyId(PolicyId requestedPolicyId) {
      return Optional.ofNullable(value).filter(ignored -> requestedPolicyId.equals(policyId));
    }

    @Override
    public boolean reservePolicy(OnboardingId onboardingId, PolicyId requestedPolicyId) {
      if (value == null || !value.onboardingId().equals(onboardingId)) {
        return false;
      }
      if (policyId == null) {
        policyId = requestedPolicyId;
      }
      return policyId.equals(requestedPolicyId);
    }

    @Override
    public Onboarding save(Onboarding onboarding) {
      if (value == null) {
        value = onboarding;
      }
      return value;
    }
  }
}
