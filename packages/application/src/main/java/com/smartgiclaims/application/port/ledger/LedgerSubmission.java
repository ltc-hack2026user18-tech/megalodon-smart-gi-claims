package com.smartgiclaims.application.port.ledger;

import java.time.Instant;

public record LedgerSubmission(
    LedgerOperationRef operationRef, LedgerOperationState state, Instant submittedAt) {
  public LedgerSubmission {
    operationRef = LedgerValues.require(operationRef, "operationRef");
    state = LedgerValues.require(state, "state");
    submittedAt = LedgerValues.require(submittedAt, "submittedAt");
  }
}
