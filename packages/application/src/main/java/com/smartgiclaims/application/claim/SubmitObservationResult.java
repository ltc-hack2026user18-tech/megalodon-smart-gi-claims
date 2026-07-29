package com.smartgiclaims.application.claim;

import com.smartgiclaims.application.port.ledger.LedgerOperationRef;
import com.smartgiclaims.application.port.ledger.LedgerOperationState;
import com.smartgiclaims.domain.OperationId;
import com.smartgiclaims.domain.PolicyId;
import com.smartgiclaims.domain.ReasonCode;
import java.util.Objects;
import java.util.Optional;

public record SubmitObservationResult(
    OperationId operationId,
    PolicyId policyId,
    LedgerOperationRef ledgerOperationRef,
    LedgerOperationState operationState,
    Optional<ReasonCode> decisionReason) {
  public SubmitObservationResult {
    Objects.requireNonNull(operationId, "operationId must not be null");
    Objects.requireNonNull(policyId, "policyId must not be null");
    Objects.requireNonNull(ledgerOperationRef, "ledgerOperationRef must not be null");
    Objects.requireNonNull(operationState, "operationState must not be null");
    decisionReason = Objects.requireNonNull(decisionReason, "decisionReason");
  }
}
