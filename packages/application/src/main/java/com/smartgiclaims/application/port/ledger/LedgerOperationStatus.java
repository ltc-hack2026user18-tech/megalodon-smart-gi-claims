package com.smartgiclaims.application.port.ledger;

import com.smartgiclaims.domain.ReasonCode;
import java.time.Instant;
import java.util.Optional;

public record LedgerOperationStatus(
    LedgerOperationRef operationRef,
    LedgerOperationState state,
    Optional<LedgerPolicyRef> policyRef,
    Optional<ReasonCode> reasonCode,
    Optional<String> resultHash,
    Instant updatedAt) {
  public LedgerOperationStatus {
    operationRef = LedgerValues.require(operationRef, "operationRef");
    state = LedgerValues.require(state, "state");
    policyRef = LedgerValues.require(policyRef, "policyRef");
    reasonCode = LedgerValues.require(reasonCode, "reasonCode");
    resultHash = LedgerValues.require(resultHash, "resultHash");
    updatedAt = LedgerValues.require(updatedAt, "updatedAt");
  }
}
