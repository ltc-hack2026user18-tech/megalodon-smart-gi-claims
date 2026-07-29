package com.smartgiclaims.application.automation;

import com.smartgiclaims.domain.ActorRef;
import com.smartgiclaims.domain.PolicyId;
import java.time.Instant;
import java.util.Objects;

public record PolicyAutomationState(
    PolicyId policyId, boolean paused, String reasonHash, ActorRef changedBy, Instant updatedAt) {
  public PolicyAutomationState {
    Objects.requireNonNull(policyId, "policyId must not be null");
    reasonHash = requireText(reasonHash, "reasonHash");
    Objects.requireNonNull(changedBy, "changedBy must not be null");
    Objects.requireNonNull(updatedAt, "updatedAt must not be null");
  }

  private static String requireText(String value, String name) {
    Objects.requireNonNull(value, name + " must not be null");
    if (value.isBlank()) {
      throw new IllegalArgumentException(name + " must not be blank");
    }
    return value;
  }
}
