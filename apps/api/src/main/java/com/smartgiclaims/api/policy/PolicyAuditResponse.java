package com.smartgiclaims.api.policy;

import com.smartgiclaims.application.audit.PolicyAudit;
import com.smartgiclaims.application.port.ledger.LedgerOperationRef;
import com.smartgiclaims.application.port.persistence.AuditEvent;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

record PolicyAuditResponse(UUID policyId, List<Event> events) {
  static PolicyAuditResponse from(PolicyAudit audit) {
    return new PolicyAuditResponse(
        audit.policyId().value(), audit.events().stream().map(Event::from).toList());
  }

  record Event(
      UUID eventId,
      Instant occurredAt,
      String correlationId,
      String actorType,
      String actorId,
      String action,
      String entityType,
      String afterState,
      String reasonCode,
      String requestHash,
      String ledgerBackend,
      String ledgerOperationRef,
      String payoutAttemptRef,
      String outcome) {
    static Event from(AuditEvent event) {
      return new Event(
          event.eventId(),
          event.occurredAt(),
          event.correlationId(),
          event.actorType(),
          event.actorId(),
          event.action(),
          event.entityType(),
          event.afterState().orElse(null),
          event.reasonCode().map(Enum::name).orElse(null),
          event.requestHash(),
          event.ledgerBackend().map(Enum::name).orElse(null),
          event.ledgerOperationRef().map(LedgerOperationRef::value).orElse(null),
          event.payoutAttemptRef().orElse(null),
          event.outcome());
    }
  }
}
