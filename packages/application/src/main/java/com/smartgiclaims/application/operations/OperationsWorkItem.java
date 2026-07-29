package com.smartgiclaims.application.operations;

import com.smartgiclaims.domain.PolicyId;
import com.smartgiclaims.domain.ReviewId;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

public record OperationsWorkItem(
    PolicyId policyId,
    String workItemType,
    String state,
    Optional<String> reasonCode,
    boolean automationPaused,
    Optional<ReviewId> reviewId,
    Optional<String> reviewState,
    Optional<String> payoutState,
    Instant createdAt,
    Instant updatedAt) {
  public OperationsWorkItem {
    Objects.requireNonNull(policyId, "policyId must not be null");
    Objects.requireNonNull(workItemType, "workItemType must not be null");
    if (workItemType.isBlank()) {
      throw new IllegalArgumentException("workItemType must not be blank");
    }
    Objects.requireNonNull(state, "state must not be null");
    if (state.isBlank()) {
      throw new IllegalArgumentException("state must not be blank");
    }
    Objects.requireNonNull(reasonCode, "reasonCode must not be null");
    Objects.requireNonNull(reviewId, "reviewId must not be null");
    Objects.requireNonNull(reviewState, "reviewState must not be null");
    Objects.requireNonNull(payoutState, "payoutState must not be null");
    Objects.requireNonNull(createdAt, "createdAt must not be null");
    Objects.requireNonNull(updatedAt, "updatedAt must not be null");
  }
}
