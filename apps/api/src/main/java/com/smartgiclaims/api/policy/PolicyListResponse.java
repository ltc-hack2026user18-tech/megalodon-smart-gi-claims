package com.smartgiclaims.api.policy;

import com.smartgiclaims.application.policy.PolicySummary;
import com.smartgiclaims.application.policy.PolicySummaryPage;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

record PolicySummaryResponse(
    UUID policyId,
    String productVersion,
    String policyStatus,
    String claimStatus,
    String payoutStatus,
    String reasonCode,
    String payoutCurrency,
    long payoutAmountMinorUnits,
    Instant updatedAt) {
  static PolicySummaryResponse from(PolicySummary summary) {
    return new PolicySummaryResponse(
        summary.policyId().value(),
        summary.productVersion(),
        summary.policyStatus().name(),
        summary.claimStatus().map(Enum::name).orElse(null),
        summary.payoutStatus().map(Enum::name).orElse(null),
        summary.reasonCode().name(),
        summary.benefit().currency().getCurrencyCode(),
        summary.benefit().minorUnits(),
        summary.updatedAt());
  }
}

record PolicyListResponse(List<PolicySummaryResponse> items, String nextCursor, int limit) {
  static PolicyListResponse from(PolicySummaryPage page) {
    return new PolicyListResponse(
        page.items().stream().map(PolicySummaryResponse::from).toList(),
        page.nextCursor().orElse(null),
        page.limit());
  }
}
