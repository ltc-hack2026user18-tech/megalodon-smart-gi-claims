package com.smartgiclaims.api.quote;

import com.smartgiclaims.application.quote.Quote;
import java.time.Instant;
import java.util.UUID;

record QuoteResponse(
    UUID quoteId,
    String productVersion,
    String productDisplayName,
    String ruleVersion,
    String triggerType,
    String triggerUnit,
    int triggerThreshold,
    String basisRiskNotice,
    String locationBucket,
    Instant coverStartsAt,
    Instant coverEndsAt,
    String currency,
    long benefitMinorUnits,
    int weeklyRateBasisPoints,
    int coverageBlocks,
    long basePremiumMinorUnits,
    long taxMinorUnits,
    long totalPremiumMinorUnits,
    Instant quotedAt,
    Instant expiresAt) {
  static QuoteResponse from(Quote quote) {
    return new QuoteResponse(
        quote.quoteId().value(),
        quote.productVersion(),
        quote.productDisplayName(),
        quote.ruleVersion(),
        quote.triggerType().name(),
        quote.triggerUnit(),
        quote.triggerThreshold(),
        quote.basisRiskNotice(),
        quote.locationBucket(),
        quote.coverWindow().startsAt(),
        quote.coverWindow().endsAt(),
        quote.totalPremium().currency().getCurrencyCode(),
        quote.benefit().minorUnits(),
        quote.weeklyRateBasisPoints(),
        quote.coverageBlocks(),
        quote.basePremium().minorUnits(),
        quote.tax().minorUnits(),
        quote.totalPremium().minorUnits(),
        quote.quotedAt(),
        quote.expiresAt());
  }
}
