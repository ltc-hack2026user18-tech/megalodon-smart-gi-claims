package com.smartgiclaims.application.payout;

import com.smartgiclaims.application.port.ledger.LedgerOperationState;
import com.smartgiclaims.application.port.payout.PayoutProviderStatus;
import com.smartgiclaims.domain.PayoutId;
import com.smartgiclaims.domain.PolicyId;
import com.smartgiclaims.domain.ReasonCode;
import java.util.Objects;
import java.util.Optional;

public record InitiatePayoutResult(
    PayoutId payoutId,
    PolicyId policyId,
    PayoutProviderStatus providerStatus,
    Optional<LedgerOperationState> settlementState,
    Optional<ReasonCode> settlementReason) {
  public InitiatePayoutResult {
    Objects.requireNonNull(payoutId, "payoutId must not be null");
    Objects.requireNonNull(policyId, "policyId must not be null");
    Objects.requireNonNull(providerStatus, "providerStatus must not be null");
    settlementState = Objects.requireNonNull(settlementState, "settlementState");
    settlementReason = Objects.requireNonNull(settlementReason, "settlementReason");
  }
}
