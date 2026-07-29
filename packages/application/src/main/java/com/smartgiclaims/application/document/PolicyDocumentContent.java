package com.smartgiclaims.application.document;

import com.smartgiclaims.application.product.TriggerType;
import com.smartgiclaims.domain.ActorRef;
import com.smartgiclaims.domain.CoverWindow;
import com.smartgiclaims.domain.Money;
import com.smartgiclaims.domain.PolicyId;
import java.util.Objects;

public record PolicyDocumentContent(
    PolicyId policyId,
    ActorRef issuer,
    ActorRef policyholder,
    String productVersion,
    String productDisplayName,
    String ruleVersion,
    TriggerType triggerType,
    String triggerUnit,
    String locationBucket,
    CoverWindow coverWindow,
    int triggerThreshold,
    String basisRiskNotice,
    Money benefit) {
  public PolicyDocumentContent {
    Objects.requireNonNull(policyId, "policyId must not be null");
    Objects.requireNonNull(issuer, "issuer must not be null");
    Objects.requireNonNull(policyholder, "policyholder must not be null");
    if (productVersion == null || productVersion.isBlank()) {
      throw new IllegalArgumentException("productVersion must not be blank");
    }
    if (productDisplayName == null || productDisplayName.isBlank()) {
      throw new IllegalArgumentException("productDisplayName must not be blank");
    }
    if (ruleVersion == null || ruleVersion.isBlank()) {
      throw new IllegalArgumentException("ruleVersion must not be blank");
    }
    Objects.requireNonNull(triggerType, "triggerType must not be null");
    if (triggerUnit == null || triggerUnit.isBlank()) {
      throw new IllegalArgumentException("triggerUnit must not be blank");
    }
    if (locationBucket == null || locationBucket.isBlank()) {
      throw new IllegalArgumentException("locationBucket must not be blank");
    }
    Objects.requireNonNull(coverWindow, "coverWindow must not be null");
    if (triggerThreshold < 0) {
      throw new IllegalArgumentException("triggerThreshold must not be negative");
    }
    if (basisRiskNotice == null || basisRiskNotice.isBlank()) {
      throw new IllegalArgumentException("basisRiskNotice must not be blank");
    }
    Objects.requireNonNull(benefit, "benefit must not be null");
  }
}
