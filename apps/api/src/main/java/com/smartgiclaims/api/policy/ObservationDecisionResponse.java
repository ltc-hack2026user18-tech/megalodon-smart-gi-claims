package com.smartgiclaims.api.policy;

import com.smartgiclaims.application.claim.SubmitObservationResult;
import java.util.UUID;

record ObservationDecisionResponse(
    UUID operationId,
    UUID policyId,
    String ledgerOperationRef,
    String operationState,
    String decisionReason) {
  static ObservationDecisionResponse from(SubmitObservationResult result) {
    return new ObservationDecisionResponse(
        result.operationId().value(),
        result.policyId().value(),
        result.ledgerOperationRef().value(),
        result.operationState().name(),
        result.decisionReason().map(Enum::name).orElse(null));
  }
}
