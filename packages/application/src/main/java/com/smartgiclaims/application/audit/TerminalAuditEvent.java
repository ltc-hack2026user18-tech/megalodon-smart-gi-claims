package com.smartgiclaims.application.audit;

import com.smartgiclaims.application.port.persistence.AuditEvent;
import com.smartgiclaims.application.port.persistence.JournalEntry;
import com.smartgiclaims.domain.ActorRef;
import com.smartgiclaims.domain.PayoutId;
import java.util.Optional;

public final class TerminalAuditEvent {
  private TerminalAuditEvent() {}

  public static AuditEvent from(JournalEntry entry, ActorRef actor, Optional<PayoutId> payoutId) {
    String actorValue = actor.value();
    int separator = actorValue.indexOf(':');
    String actorType = separator > 0 ? actorValue.substring(0, separator) : "authenticated";
    String actorId = separator > 0 ? actorValue.substring(separator + 1) : actorValue;
    return new AuditEvent(
        entry.operationId().value(),
        entry.finalizedAt().orElse(entry.createdAt()),
        entry.operationId().value().toString(),
        actorType,
        actorId,
        entry.operationType().name(),
        "POLICY",
        entry.policyId(),
        Optional.empty(),
        Optional.of(entry.state().name()),
        entry.resultCode(),
        entry.requestHash(),
        Optional.of(entry.backend()),
        entry.ledgerOperationRef(),
        payoutId.map(value -> value.value().toString()),
        entry.state().name());
  }
}
