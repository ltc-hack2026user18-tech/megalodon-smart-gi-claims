package com.smartgiclaims.application.claim;

import com.smartgiclaims.application.port.ledger.LedgerOperationRef;
import com.smartgiclaims.application.port.ledger.LedgerOperationState;
import com.smartgiclaims.domain.OperationId;
import com.smartgiclaims.domain.PolicyId;
import com.smartgiclaims.domain.ReasonCode;
import com.smartgiclaims.domain.ReviewId;
import java.util.Objects;
import java.util.Optional;

public record ReviewDecisionResult(
    OperationId operationId,
    PolicyId policyId,
    ReviewId reviewId,
    LedgerOperationRef ledgerOperationRef,
    LedgerOperationState state,
    Optional<ReasonCode> reasonCode) {
  public ReviewDecisionResult {
    Objects.requireNonNull(operationId, "operationId must not be null");
    Objects.requireNonNull(policyId, "policyId must not be null");
    Objects.requireNonNull(reviewId, "reviewId must not be null");
    Objects.requireNonNull(ledgerOperationRef, "ledgerOperationRef must not be null");
    Objects.requireNonNull(state, "state must not be null");
    reasonCode = Objects.requireNonNull(reasonCode, "reasonCode");
  }
}
