package com.smartgiclaims.api.product;

import com.smartgiclaims.application.product.ProductDefinition;
import java.util.List;

record ProductResponse(
    String productVersion,
    String displayName,
    String insuranceCategory,
    String useCase,
    String triggerType,
    String triggerUnit,
    int triggerThreshold,
    List<String> supportedLocationBuckets,
    String currency,
    long minimumBenefitMinorUnits,
    long maximumBenefitMinorUnits,
    long maximumCoverDurationDays,
    String ruleVersion,
    String basisRiskNotice) {
  static ProductResponse from(ProductDefinition product) {
    return new ProductResponse(
        product.productVersion(),
        product.displayName(),
        product.insuranceCategory(),
        product.useCase(),
        product.triggerType().name(),
        product.triggerUnit(),
        product.triggerThreshold(),
        product.locationWeeklyRateBasisPoints().keySet().stream().sorted().toList(),
        product.minimumBenefit().currency().getCurrencyCode(),
        product.minimumBenefit().minorUnits(),
        product.maximumBenefit().minorUnits(),
        product.maximumCoverDuration().toDays(),
        product.ruleVersion(),
        product.basisRiskNotice());
  }
}
