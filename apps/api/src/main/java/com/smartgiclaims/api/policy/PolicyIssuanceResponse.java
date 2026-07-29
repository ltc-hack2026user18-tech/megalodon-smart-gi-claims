package com.smartgiclaims.api.policy;

import com.smartgiclaims.application.policy.IssuePolicyResult;
import java.util.UUID;

record PolicyIssuanceResponse(
    UUID operationId,
    UUID policyId,
    String ledgerOperationRef,
    String state,
    String ledgerPolicyRef,
    String reasonCode) {
  static PolicyIssuanceResponse from(IssuePolicyResult result) {
    return new PolicyIssuanceResponse(
        result.operationId().value(),
        result.policyId().value(),
        result.ledgerOperationRef().value(),
        result.state().name(),
        result.ledgerPolicyRef().map(ref -> ref.value()).orElse(null),
        result.reasonCode().map(Enum::name).orElse(null));
  }
}
