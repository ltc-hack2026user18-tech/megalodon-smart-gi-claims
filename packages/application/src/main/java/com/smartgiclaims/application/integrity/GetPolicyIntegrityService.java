package com.smartgiclaims.application.integrity;

import com.smartgiclaims.application.document.PolicyDocument;
import com.smartgiclaims.application.onboarding.Onboarding;
import com.smartgiclaims.application.policy.GetPolicyStateService;
import com.smartgiclaims.application.port.persistence.OnboardingRepository;
import com.smartgiclaims.application.port.persistence.PolicyDocumentRepository;
import com.smartgiclaims.application.port.persistence.PolicyLedgerBindingRepository;
import com.smartgiclaims.application.port.persistence.PolicyTimelineReader;
import com.smartgiclaims.application.port.persistence.QuoteRepository;
import com.smartgiclaims.application.quote.Quote;
import com.smartgiclaims.application.timeline.PolicyTimelineEntry;
import com.smartgiclaims.application.timeline.PolicyTimelineEntryType;
import com.smartgiclaims.domain.PolicyId;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;

public final class GetPolicyIntegrityService {
  private static final List<String> ON_LEDGER_FIELDS =
      List.of(
          "Policy reference and lifecycle state",
          "Product and rule versions",
          "Trigger terms and decision outcomes",
          "Document commitment",
          "Review votes and settlement status");
  private static final List<String> OFF_LEDGER_FIELDS =
      List.of(
          "Customer identity and KYC evidence",
          "Legal policy document",
          "Payment instrument and bank references",
          "Raw weather or damage evidence",
          "Operational correlation metadata");

  private final PolicyLedgerBindingRepository bindings;
  private final OnboardingRepository onboardings;
  private final QuoteRepository quotes;
  private final PolicyDocumentRepository documents;
  private final PolicyTimelineReader timeline;
  private final GetPolicyStateService policyState;

  public GetPolicyIntegrityService(
      PolicyLedgerBindingRepository bindings,
      OnboardingRepository onboardings,
      QuoteRepository quotes,
      PolicyDocumentRepository documents,
      PolicyTimelineReader timeline,
      GetPolicyStateService policyState) {
    this.bindings = Objects.requireNonNull(bindings, "bindings must not be null");
    this.onboardings = Objects.requireNonNull(onboardings, "onboardings must not be null");
    this.quotes = Objects.requireNonNull(quotes, "quotes must not be null");
    this.documents = Objects.requireNonNull(documents, "documents must not be null");
    this.timeline = Objects.requireNonNull(timeline, "timeline must not be null");
    this.policyState = Objects.requireNonNull(policyState, "policyState must not be null");
  }

  public PolicyIntegrity get(PolicyId policyId) {
    var binding =
        bindings
            .findByPolicyId(policyId)
            .orElseThrow(() -> new NoSuchElementException("policy was not found"));
    Onboarding onboarding =
        onboardings
            .findByIssuedPolicyId(policyId)
            .orElseThrow(
                () -> new IllegalStateException("policy onboarding evidence was not found"));
    Quote quote =
        quotes
            .findById(onboarding.quoteId())
            .orElseThrow(() -> new IllegalStateException("policy quote evidence was not found"));
    PolicyDocument document =
        documents
            .find(policyId)
            .orElseThrow(() -> new IllegalStateException("policy document evidence was not found"));
    var state = policyState.get(policyId);
    var latestUpdate =
        timeline.findByPolicyId(policyId).stream()
            .filter(entry -> entry.entryType() == PolicyTimelineEntryType.LEDGER_OPERATION)
            .max(Comparator.comparing(PolicyTimelineEntry::occurredAt));

    return new PolicyIntegrity(
        policyId,
        binding.backend(),
        binding.network(),
        binding.contractSchemaVersion(),
        binding.boundAt(),
        quote.productVersion(),
        quote.productDisplayName(),
        quote.ruleVersion(),
        quote.triggerType(),
        quote.triggerUnit(),
        quote.triggerThreshold(),
        quote.coverWindow().startsAt(),
        quote.coverWindow().endsAt(),
        state.policyStatus(),
        state.claimStatus(),
        state.payoutStatus(),
        state.reasonCode(),
        state.updatedAt(),
        document.sha256(),
        document.sha256().equals(sha256(document.content())),
        latestUpdate.map(PolicyTimelineEntry::entryId),
        latestUpdate.map(PolicyTimelineEntry::action),
        latestUpdate.map(PolicyTimelineEntry::status),
        true,
        ON_LEDGER_FIELDS,
        OFF_LEDGER_FIELDS);
  }

  private static String sha256(byte[] content) {
    try {
      return "sha256:"
          + HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
    } catch (NoSuchAlgorithmException exception) {
      throw new IllegalStateException("SHA-256 is unavailable", exception);
    }
  }
}
