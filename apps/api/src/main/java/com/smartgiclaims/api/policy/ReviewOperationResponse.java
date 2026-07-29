package com.smartgiclaims.api.policy;

import com.smartgiclaims.application.claim.ReviewDecisionResult;
import com.smartgiclaims.application.claim.ReviewRequestResult;
import java.util.UUID;

record ReviewOperationResponse(
    UUID operationId,
    UUID policyId,
    UUID reviewId,
    String ledgerOperationRef,
    String operationState,
    String reasonCode) {
  static ReviewOperationResponse from(ReviewRequestResult result) {
    return new ReviewOperationResponse(
        result.operationId().value(),
        result.policyId().value(),
        result.reviewId().value(),
        result.ledgerOperationRef().value(),
        result.state().name(),
        result.reasonCode().map(Enum::name).orElse(null));
  }

  static ReviewOperationResponse from(ReviewDecisionResult result) {
    return new ReviewOperationResponse(
        result.operationId().value(),
        result.policyId().value(),
        result.reviewId().value(),
        result.ledgerOperationRef().value(),
        result.state().name(),
        result.reasonCode().map(Enum::name).orElse(null));
  }
}
