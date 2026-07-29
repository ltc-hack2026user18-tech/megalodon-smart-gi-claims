package com.smartgiclaims.application.product;

import com.smartgiclaims.domain.CoverWindow;
import com.smartgiclaims.domain.Money;
import java.time.Duration;
import java.util.Map;
import java.util.Objects;

public record ProductDefinition(
    String productVersion,
    String displayName,
    String insuranceCategory,
    String useCase,
    TriggerType triggerType,
    String triggerUnit,
    int triggerThreshold,
    Map<String, Integer> locationWeeklyRateBasisPoints,
    Money minimumBenefit,
    Money maximumBenefit,
    Duration maximumCoverDuration,
    String ruleVersion,
    boolean active,
    String basisRiskNotice) {
  public ProductDefinition {
    productVersion = requireText(productVersion, "productVersion");
    displayName = requireText(displayName, "displayName");
    insuranceCategory = requireText(insuranceCategory, "insuranceCategory");
    useCase = requireText(useCase, "useCase");
    Objects.requireNonNull(triggerType, "triggerType must not be null");
    triggerUnit = requireText(triggerUnit, "triggerUnit");
    if (triggerThreshold < 0) {
      throw new IllegalArgumentException("triggerThreshold must not be negative");
    }
    locationWeeklyRateBasisPoints = Map.copyOf(locationWeeklyRateBasisPoints);
    if (locationWeeklyRateBasisPoints.isEmpty()
        || locationWeeklyRateBasisPoints.entrySet().stream()
            .anyMatch(
                entry ->
                    entry.getKey() == null
                        || entry.getKey().isBlank()
                        || entry.getValue() == null
                        || entry.getValue() <= 0)) {
      throw new IllegalArgumentException("location rates must contain positive values");
    }
    Objects.requireNonNull(minimumBenefit, "minimumBenefit must not be null");
    Objects.requireNonNull(maximumBenefit, "maximumBenefit must not be null");
    if (!minimumBenefit.currency().equals(maximumBenefit.currency())
        || minimumBenefit.minorUnits() <= 0
        || minimumBenefit.minorUnits() > maximumBenefit.minorUnits()) {
      throw new IllegalArgumentException("benefit limits must use one currency in ascending order");
    }
    Objects.requireNonNull(maximumCoverDuration, "maximumCoverDuration must not be null");
    if (maximumCoverDuration.isZero() || maximumCoverDuration.isNegative()) {
      throw new IllegalArgumentException("maximumCoverDuration must be positive");
    }
    ruleVersion = requireText(ruleVersion, "ruleVersion");
    basisRiskNotice = requireText(basisRiskNotice, "basisRiskNotice");
  }

  public int weeklyRateBasisPoints(String locationBucket) {
    return java.util.Optional.ofNullable(locationWeeklyRateBasisPoints.get(locationBucket))
        .orElseThrow(
            () ->
                new IllegalArgumentException(
                    "location bucket is not supported: " + locationBucket));
  }

  public void validateQuote(CoverWindow coverWindow, Money benefit) {
    Objects.requireNonNull(coverWindow, "coverWindow must not be null");
    Objects.requireNonNull(benefit, "benefit must not be null");
    if (!active) {
      throw new IllegalArgumentException("product is not active: " + productVersion);
    }
    if (!benefit.currency().equals(minimumBenefit.currency())
        || benefit.minorUnits() < minimumBenefit.minorUnits()
        || benefit.minorUnits() > maximumBenefit.minorUnits()) {
      throw new IllegalArgumentException("benefit is outside the product limits");
    }
    Duration requestedDuration = Duration.between(coverWindow.startsAt(), coverWindow.endsAt());
    if (requestedDuration.compareTo(maximumCoverDuration) > 0) {
      throw new IllegalArgumentException("cover duration exceeds the product limit");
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
