package com.smartgiclaims.application.policy;

import com.smartgiclaims.application.port.ledger.LedgerOperationRef;
import com.smartgiclaims.application.port.ledger.LedgerOperationState;
import com.smartgiclaims.application.port.ledger.LedgerPolicyRef;
import com.smartgiclaims.domain.OperationId;
import com.smartgiclaims.domain.PolicyId;
import com.smartgiclaims.domain.ReasonCode;
import java.util.Objects;
import java.util.Optional;

public record IssuePolicyResult(
    OperationId operationId,
    PolicyId policyId,
    LedgerOperationRef ledgerOperationRef,
    LedgerOperationState state,
    Optional<LedgerPolicyRef> ledgerPolicyRef,
    Optional<ReasonCode> reasonCode) {
  public IssuePolicyResult {
    Objects.requireNonNull(operationId, "operationId must not be null");
    Objects.requireNonNull(policyId, "policyId must not be null");
    Objects.requireNonNull(ledgerOperationRef, "ledgerOperationRef must not be null");
    Objects.requireNonNull(state, "state must not be null");
    ledgerPolicyRef = Objects.requireNonNull(ledgerPolicyRef, "ledgerPolicyRef");
    reasonCode = Objects.requireNonNull(reasonCode, "reasonCode");
  }
}
