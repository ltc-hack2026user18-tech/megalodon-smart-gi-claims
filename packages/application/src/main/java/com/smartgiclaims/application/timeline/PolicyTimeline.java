package com.smartgiclaims.application.timeline;

import com.smartgiclaims.domain.PolicyId;
import java.util.List;
import java.util.Objects;

public record PolicyTimeline(PolicyId policyId, List<PolicyTimelineEntry> entries) {
  public PolicyTimeline {
    Objects.requireNonNull(policyId, "policyId must not be null");
    entries = List.copyOf(Objects.requireNonNull(entries, "entries must not be null"));
  }
}
