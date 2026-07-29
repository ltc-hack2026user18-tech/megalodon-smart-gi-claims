package com.smartgiclaims.api.policy;

import com.smartgiclaims.application.port.ledger.GovernedPolicyState;
import java.time.Instant;
import java.util.UUID;

record PolicyStateResponse(
    UUID policyId,
    String policyStatus,
    String claimStatus,
    String payoutStatus,
    String reasonCode,
    String productVersion,
    String payoutCurrency,
    long payoutAmountMinorUnits,
    Instant updatedAt) {
  static PolicyStateResponse from(GovernedPolicyState state) {
    return new PolicyStateResponse(
        state.policyId().value(),
        state.policyStatus().name(),
        state.claimStatus().map(Enum::name).orElse(null),
        state.payoutStatus().map(Enum::name).orElse(null),
        state.reasonCode().name(),
        state.productVersion(),
        state.payoutAmount().currency().getCurrencyCode(),
        state.payoutAmount().minorUnits(),
        state.updatedAt());
  }
}
