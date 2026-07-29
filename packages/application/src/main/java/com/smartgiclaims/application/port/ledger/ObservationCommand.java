package com.smartgiclaims.application.port.ledger;

import com.smartgiclaims.domain.ActorRef;
import com.smartgiclaims.domain.PolicyId;
import java.time.Instant;

public record ObservationCommand(
    PolicyId policyId,
    ActorRef oracle,
    String eventId,
    Instant observedAt,
    int rainfallMillimetres,
    String sourceHash,
    String idempotencyKey) {
  public ObservationCommand {
    policyId = LedgerValues.require(policyId, "policyId");
    oracle = LedgerValues.require(oracle, "oracle");
    eventId = LedgerValues.requireText(eventId, "eventId");
    observedAt = LedgerValues.require(observedAt, "observedAt");
    if (rainfallMillimetres < 0) {
      throw new IllegalArgumentException("rainfallMillimetres must not be negative");
    }
    sourceHash = LedgerValues.requireText(sourceHash, "sourceHash");
    idempotencyKey = LedgerValues.requireText(idempotencyKey, "idempotencyKey");
  }
}
