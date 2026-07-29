package com.smartgiclaims.application.port.ledger;

import com.smartgiclaims.domain.ClaimStatus;
import com.smartgiclaims.domain.Money;
import com.smartgiclaims.domain.PayoutStatus;
import com.smartgiclaims.domain.PolicyId;
import com.smartgiclaims.domain.PolicyStatus;
import com.smartgiclaims.domain.ReasonCode;
import java.time.Instant;
import java.util.Optional;

public record GovernedPolicyState(
    PolicyId policyId,
    PolicyStatus policyStatus,
    Optional<ClaimStatus> claimStatus,
    Optional<PayoutStatus> payoutStatus,
    ReasonCode reasonCode,
    String productVersion,
    Money payoutAmount,
    Instant updatedAt) {
  public GovernedPolicyState {
    policyId = LedgerValues.require(policyId, "policyId");
    policyStatus = LedgerValues.require(policyStatus, "policyStatus");
    claimStatus = LedgerValues.require(claimStatus, "claimStatus");
    payoutStatus = LedgerValues.require(payoutStatus, "payoutStatus");
    reasonCode = LedgerValues.require(reasonCode, "reasonCode");
    productVersion = LedgerValues.requireText(productVersion, "productVersion");
    payoutAmount = LedgerValues.require(payoutAmount, "payoutAmount");
    updatedAt = LedgerValues.require(updatedAt, "updatedAt");
  }
}
