package com.smartgiclaims.application.policy;

import com.smartgiclaims.application.document.PolicyDocumentContent;
import com.smartgiclaims.application.port.document.PolicyDocumentGenerator;
import com.smartgiclaims.application.port.ledger.IssuePolicyCommand;
import com.smartgiclaims.application.port.ledger.LedgerOperationState;
import com.smartgiclaims.application.port.persistence.OnboardingRepository;
import com.smartgiclaims.application.port.persistence.PolicyDocumentRepository;
import com.smartgiclaims.application.port.persistence.QuoteRepository;
import java.time.Clock;
import java.util.NoSuchElementException;
import java.util.Objects;

public final class PurchasePolicyService {
  private final OnboardingRepository onboarding;
  private final QuoteRepository quotes;
  private final IssuePolicyService issuance;
  private final PolicyDocumentGenerator documentGenerator;
  private final PolicyDocumentRepository documents;
  private final Clock clock;

  public PurchasePolicyService(
      OnboardingRepository onboarding,
      QuoteRepository quotes,
      IssuePolicyService issuance,
      PolicyDocumentGenerator documentGenerator,
      PolicyDocumentRepository documents,
      Clock clock) {
    this.onboarding = Objects.requireNonNull(onboarding, "onboarding must not be null");
    this.quotes = Objects.requireNonNull(quotes, "quotes must not be null");
    this.issuance = Objects.requireNonNull(issuance, "issuance must not be null");
    this.documentGenerator =
        Objects.requireNonNull(documentGenerator, "documentGenerator must not be null");
    this.documents = Objects.requireNonNull(documents, "documents must not be null");
    this.clock = Objects.requireNonNull(clock, "clock must not be null");
  }

  public IssuePolicyResult purchase(PurchasePolicyInput input) {
    Objects.requireNonNull(input, "input must not be null");
    var completed =
        onboarding
            .findById(input.onboardingId())
            .filter(value -> value.policyholder().equals(input.policyholder()))
            .filter(value -> value.state().equals("READY_FOR_POLICY_ISSUANCE"))
            .orElseThrow(() -> new NoSuchElementException("onboarding was not found"));
    var quote =
        quotes
            .findById(completed.quoteId())
            .filter(value -> value.policyholder().equals(input.policyholder()))
            .orElseThrow(() -> new NoSuchElementException("quote was not found"));
    if (!clock.instant().isBefore(quote.expiresAt())) {
      throw new IllegalStateException("quote has expired");
    }
    if (!onboarding.reservePolicy(input.onboardingId(), input.policyId())) {
      throw new IllegalStateException("onboarding is already bound to another policy");
    }
    var document =
        documentGenerator.generate(
            new PolicyDocumentContent(
                input.policyId(),
                input.issuer(),
                input.policyholder(),
                quote.productVersion(),
                quote.productDisplayName(),
                quote.ruleVersion(),
                quote.triggerType(),
                quote.triggerUnit(),
                quote.locationBucket(),
                quote.coverWindow(),
                quote.triggerThreshold(),
                quote.basisRiskNotice(),
                quote.benefit()));
    IssuePolicyResult result =
        issuance.issue(
            new IssuePolicyCommand(
                input.policyId(),
                input.issuer(),
                input.policyholder(),
                quote.productVersion(),
                quote.coverWindow(),
                quote.locationBucket(),
                quote.triggerThreshold(),
                quote.benefit(),
                document.sha256(),
                input.idempotencyKey()));
    if (result.state() == LedgerOperationState.FINALIZED) {
      documents.saveImmutable(document);
    }
    return result;
  }
}
