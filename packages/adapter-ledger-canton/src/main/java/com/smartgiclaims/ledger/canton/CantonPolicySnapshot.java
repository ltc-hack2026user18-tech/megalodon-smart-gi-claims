package com.smartgiclaims.ledger.canton;

import com.smartgiclaims.domain.ClaimStatus;
import com.smartgiclaims.domain.Money;
import com.smartgiclaims.domain.PayoutStatus;
import com.smartgiclaims.domain.PolicyId;
import com.smartgiclaims.domain.PolicyStatus;
import com.smartgiclaims.domain.ReasonCode;
import java.time.Instant;
import java.util.Optional;

record CantonPolicySnapshot(
    String contractId,
    PolicyId policyId,
    PolicyStatus policyStatus,
    Optional<ClaimStatus> claimStatus,
    Optional<PayoutStatus> payoutStatus,
    ReasonCode reasonCode,
    String productVersion,
    Money payoutAmount,
    String locationCommitment,
    Instant updatedAt) {
  CantonPolicySnapshot {
    java.util.Objects.requireNonNull(contractId, "contractId must not be null");
    java.util.Objects.requireNonNull(policyId, "policyId must not be null");
    java.util.Objects.requireNonNull(policyStatus, "policyStatus must not be null");
    java.util.Objects.requireNonNull(claimStatus, "claimStatus must not be null");
    java.util.Objects.requireNonNull(payoutStatus, "payoutStatus must not be null");
    java.util.Objects.requireNonNull(reasonCode, "reasonCode must not be null");
    java.util.Objects.requireNonNull(productVersion, "productVersion must not be null");
    java.util.Objects.requireNonNull(payoutAmount, "payoutAmount must not be null");
    java.util.Objects.requireNonNull(locationCommitment, "locationCommitment must not be null");
    java.util.Objects.requireNonNull(updatedAt, "updatedAt must not be null");
  }
}
