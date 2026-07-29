package com.smartgiclaims.application.policy;

import com.smartgiclaims.domain.ClaimStatus;
import com.smartgiclaims.domain.Money;
import com.smartgiclaims.domain.PayoutStatus;
import com.smartgiclaims.domain.PolicyId;
import com.smartgiclaims.domain.PolicyStatus;
import com.smartgiclaims.domain.ReasonCode;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

public record PolicySummary(
    PolicyId policyId,
    String productVersion,
    PolicyStatus policyStatus,
    Optional<ClaimStatus> claimStatus,
    Optional<PayoutStatus> payoutStatus,
    ReasonCode reasonCode,
    Money benefit,
    Instant updatedAt) {
  public PolicySummary {
    Objects.requireNonNull(policyId, "policyId must not be null");
    Objects.requireNonNull(productVersion, "productVersion must not be null");
    if (productVersion.isBlank()) {
      throw new IllegalArgumentException("productVersion must not be blank");
    }
    Objects.requireNonNull(policyStatus, "policyStatus must not be null");
    Objects.requireNonNull(claimStatus, "claimStatus must not be null");
    Objects.requireNonNull(payoutStatus, "payoutStatus must not be null");
    Objects.requireNonNull(reasonCode, "reasonCode must not be null");
    Objects.requireNonNull(benefit, "benefit must not be null");
    Objects.requireNonNull(updatedAt, "updatedAt must not be null");
  }
}
