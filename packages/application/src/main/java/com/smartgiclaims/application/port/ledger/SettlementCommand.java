package com.smartgiclaims.application.port.ledger;

import com.smartgiclaims.domain.ActorRef;
import com.smartgiclaims.domain.PayoutId;
import com.smartgiclaims.domain.PolicyId;
import java.time.Instant;

public record SettlementCommand(
    PolicyId policyId,
    PayoutId payoutId,
    ActorRef operator,
    boolean succeeded,
    String referenceHash,
    String idempotencyKey,
    Instant recordedAt) {
  public SettlementCommand {
    policyId = LedgerValues.require(policyId, "policyId");
    payoutId = LedgerValues.require(payoutId, "payoutId");
    operator = LedgerValues.require(operator, "operator");
    referenceHash = LedgerValues.requireText(referenceHash, "referenceHash");
    idempotencyKey = LedgerValues.requireText(idempotencyKey, "idempotencyKey");
    recordedAt = LedgerValues.require(recordedAt, "recordedAt");
  }
}
