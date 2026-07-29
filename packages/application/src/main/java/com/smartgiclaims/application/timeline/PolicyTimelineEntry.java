package com.smartgiclaims.application.timeline;

import com.smartgiclaims.application.port.ledger.LedgerBackend;
import com.smartgiclaims.application.port.ledger.LedgerOperationRef;
import com.smartgiclaims.domain.PayoutId;
import com.smartgiclaims.domain.PolicyId;
import com.smartgiclaims.domain.ReasonCode;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public record PolicyTimelineEntry(
    UUID entryId,
    PolicyId policyId,
    PolicyTimelineEntryType entryType,
    PolicyTimelineAction action,
    PolicyTimelineStatus status,
    Optional<ReasonCode> reasonCode,
    Optional<LedgerBackend> ledgerBackend,
    Optional<LedgerOperationRef> ledgerOperationRef,
    Optional<PayoutId> payoutId,
    Optional<String> providerReference,
    Instant occurredAt,
    Optional<Instant> completedAt) {
  public PolicyTimelineEntry {
    Objects.requireNonNull(entryId, "entryId must not be null");
    Objects.requireNonNull(policyId, "policyId must not be null");
    Objects.requireNonNull(entryType, "entryType must not be null");
    Objects.requireNonNull(action, "action must not be null");
    Objects.requireNonNull(status, "status must not be null");
    reasonCode = Objects.requireNonNull(reasonCode, "reasonCode");
    ledgerBackend = Objects.requireNonNull(ledgerBackend, "ledgerBackend");
    ledgerOperationRef = Objects.requireNonNull(ledgerOperationRef, "ledgerOperationRef");
    payoutId = Objects.requireNonNull(payoutId, "payoutId");
    providerReference = Objects.requireNonNull(providerReference, "providerReference");
    Objects.requireNonNull(occurredAt, "occurredAt must not be null");
    completedAt = Objects.requireNonNull(completedAt, "completedAt");
  }
}
