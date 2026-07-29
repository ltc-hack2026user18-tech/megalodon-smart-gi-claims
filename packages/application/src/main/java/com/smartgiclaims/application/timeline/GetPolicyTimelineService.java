package com.smartgiclaims.application.timeline;

import com.smartgiclaims.application.port.persistence.PolicyLedgerBindingRepository;
import com.smartgiclaims.application.port.persistence.PolicyTimelineReader;
import com.smartgiclaims.domain.PolicyId;
import java.util.NoSuchElementException;
import java.util.Objects;

public final class GetPolicyTimelineService {
  private final PolicyTimelineReader timeline;
  private final PolicyLedgerBindingRepository bindings;

  public GetPolicyTimelineService(
      PolicyTimelineReader timeline, PolicyLedgerBindingRepository bindings) {
    this.timeline = Objects.requireNonNull(timeline, "timeline must not be null");
    this.bindings = Objects.requireNonNull(bindings, "bindings must not be null");
  }

  public PolicyTimeline get(PolicyId policyId) {
    Objects.requireNonNull(policyId, "policyId must not be null");
    if (bindings.findByPolicyId(policyId).isEmpty()) {
      throw new NoSuchElementException("policy was not found");
    }
    return new PolicyTimeline(policyId, timeline.findByPolicyId(policyId));
  }
}
