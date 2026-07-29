package com.smartgiclaims.api.policy;

import com.smartgiclaims.application.payout.InitiatePayoutResult;
import java.util.UUID;

record PayoutOperationResponse(
    UUID payoutId,
    UUID policyId,
    String providerStatus,
    String settlementState,
    String settlementReason) {
  static PayoutOperationResponse from(InitiatePayoutResult result) {
    return new PayoutOperationResponse(
        result.payoutId().value(),
        result.policyId().value(),
        result.providerStatus().name(),
        result.settlementState().map(Enum::name).orElse(null),
        result.settlementReason().map(Enum::name).orElse(null));
  }
}
