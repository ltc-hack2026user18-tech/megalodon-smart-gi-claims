package com.smartgiclaims.api.policy;

import com.smartgiclaims.application.timeline.PolicyTimeline;
import com.smartgiclaims.application.timeline.PolicyTimelineEntry;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

record PolicyTimelineResponse(UUID policyId, List<Entry> entries) {
  static PolicyTimelineResponse from(PolicyTimeline timeline) {
    return new PolicyTimelineResponse(
        timeline.policyId().value(), timeline.entries().stream().map(Entry::from).toList());
  }

  record Entry(
      UUID entryId,
      String entryType,
      String action,
      String status,
      String reasonCode,
      String ledgerBackend,
      String ledgerOperationRef,
      UUID payoutId,
      String providerReference,
      Instant occurredAt,
      Instant completedAt) {
    static Entry from(PolicyTimelineEntry entry) {
      return new Entry(
          entry.entryId(),
          entry.entryType().name(),
          entry.action().name(),
          entry.status().name(),
          entry.reasonCode().map(Enum::name).orElse(null),
          entry.ledgerBackend().map(Enum::name).orElse(null),
          entry.ledgerOperationRef().map(value -> value.value()).orElse(null),
          entry.payoutId().map(value -> value.value()).orElse(null),
          entry.providerReference().orElse(null),
          entry.occurredAt(),
          entry.completedAt().orElse(null));
    }
  }
}
