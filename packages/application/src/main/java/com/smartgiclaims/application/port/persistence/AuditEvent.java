package com.smartgiclaims.application.port.persistence;

import com.smartgiclaims.application.port.ledger.LedgerBackend;
import com.smartgiclaims.application.port.ledger.LedgerOperationRef;
import com.smartgiclaims.domain.PolicyId;
import com.smartgiclaims.domain.ReasonCode;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public record AuditEvent(
    UUID eventId,
    Instant occurredAt,
    String correlationId,
    String actorType,
    String actorId,
    String action,
    String entityType,
    PolicyId entityId,
    Optional<String> beforeState,
    Optional<String> afterState,
    Optional<ReasonCode> reasonCode,
    String requestHash,
    Optional<LedgerBackend> ledgerBackend,
    Optional<LedgerOperationRef> ledgerOperationRef,
    Optional<String> payoutAttemptRef,
    String outcome) {
  public AuditEvent {
    Objects.requireNonNull(eventId, "eventId must not be null");
    Objects.requireNonNull(occurredAt, "occurredAt must not be null");
    correlationId = requireText(correlationId, "correlationId");
    actorType = requireText(actorType, "actorType");
    actorId = requireText(actorId, "actorId");
    action = requireText(action, "action");
    entityType = requireText(entityType, "entityType");
    Objects.requireNonNull(entityId, "entityId must not be null");
    beforeState = Objects.requireNonNull(beforeState, "beforeState");
    afterState = Objects.requireNonNull(afterState, "afterState");
    reasonCode = Objects.requireNonNull(reasonCode, "reasonCode");
    requestHash = requireText(requestHash, "requestHash");
    ledgerBackend = Objects.requireNonNull(ledgerBackend, "ledgerBackend");
    ledgerOperationRef = Objects.requireNonNull(ledgerOperationRef, "ledgerOperationRef");
    payoutAttemptRef = Objects.requireNonNull(payoutAttemptRef, "payoutAttemptRef");
    outcome = requireText(outcome, "outcome");
  }

  private static String requireText(String value, String name) {
    Objects.requireNonNull(value, name + " must not be null");
    if (value.isBlank()) {
      throw new IllegalArgumentException(name + " must not be blank");
    }
    return value;
  }
}
