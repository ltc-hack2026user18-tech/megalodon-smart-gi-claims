package com.smartgiclaims.api.policy;

import com.smartgiclaims.application.automation.PolicyAutomationState;
import java.time.Instant;
import java.util.UUID;

record PolicyAutomationResponse(
    UUID policyId, boolean paused, String reasonHash, String changedBy, Instant updatedAt) {
  static PolicyAutomationResponse active(UUID policyId) {
    return new PolicyAutomationResponse(policyId, false, null, null, null);
  }

  static PolicyAutomationResponse from(PolicyAutomationState state) {
    return new PolicyAutomationResponse(
        state.policyId().value(),
        state.paused(),
        state.reasonHash(),
        state.changedBy().value(),
        state.updatedAt());
  }
}
