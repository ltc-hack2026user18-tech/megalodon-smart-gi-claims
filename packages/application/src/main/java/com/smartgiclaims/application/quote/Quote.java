package com.smartgiclaims.application.quote;

import com.smartgiclaims.application.product.TriggerType;
import com.smartgiclaims.domain.ActorRef;
import com.smartgiclaims.domain.CoverWindow;
import com.smartgiclaims.domain.Money;
import com.smartgiclaims.domain.QuoteId;
import java.time.Instant;
import java.util.Objects;

public record Quote(
    QuoteId quoteId,
    ActorRef policyholder,
    String productVersion,
    String productDisplayName,
    String ruleVersion,
    TriggerType triggerType,
    String triggerUnit,
    int triggerThreshold,
    String basisRiskNotice,
    String locationBucket,
    CoverWindow coverWindow,
    Money benefit,
    int weeklyRateBasisPoints,
    int coverageBlocks,
    Money basePremium,
    Money tax,
    Money totalPremium,
    String idempotencyKey,
    String requestHash,
    Instant quotedAt,
    Instant expiresAt) {
  public Quote {
    Objects.requireNonNull(quoteId, "quoteId must not be null");
    Objects.requireNonNull(policyholder, "policyholder must not be null");
    productVersion = requireText(productVersion, "productVersion");
    productDisplayName = requireText(productDisplayName, "productDisplayName");
    ruleVersion = requireText(ruleVersion, "ruleVersion");
    Objects.requireNonNull(triggerType, "triggerType must not be null");
    triggerUnit = requireText(triggerUnit, "triggerUnit");
    if (triggerThreshold < 0) {
      throw new IllegalArgumentException("triggerThreshold must not be negative");
    }
    basisRiskNotice = requireText(basisRiskNotice, "basisRiskNotice");
    locationBucket = requireText(locationBucket, "locationBucket");
    Objects.requireNonNull(coverWindow, "coverWindow must not be null");
    Objects.requireNonNull(benefit, "benefit must not be null");
    if (weeklyRateBasisPoints <= 0 || coverageBlocks <= 0) {
      throw new IllegalArgumentException("pricing values must be positive");
    }
    Objects.requireNonNull(basePremium, "basePremium must not be null");
    Objects.requireNonNull(tax, "tax must not be null");
    Objects.requireNonNull(totalPremium, "totalPremium must not be null");
    idempotencyKey = requireText(idempotencyKey, "idempotencyKey");
    requestHash = requireText(requestHash, "requestHash");
    Objects.requireNonNull(quotedAt, "quotedAt must not be null");
    Objects.requireNonNull(expiresAt, "expiresAt must not be null");
    if (!quotedAt.isBefore(expiresAt)) {
      throw new IllegalArgumentException("quote must expire after it is created");
    }
  }

  private static String requireText(String value, String name) {
    Objects.requireNonNull(value, name + " must not be null");
    if (value.isBlank()) {
      throw new IllegalArgumentException(name + " must not be blank");
    }
    return value;
  }
}
