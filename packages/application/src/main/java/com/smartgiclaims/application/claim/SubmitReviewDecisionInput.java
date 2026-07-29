package com.smartgiclaims.application.claim;

import com.smartgiclaims.domain.ActorRef;
import com.smartgiclaims.domain.PolicyId;
import com.smartgiclaims.domain.ReviewId;
import java.util.Objects;

public record SubmitReviewDecisionInput(
    PolicyId policyId,
    ReviewId reviewId,
    ActorRef reviewer,
    boolean approved,
    String reasonHash,
    String idempotencyKey) {
  public SubmitReviewDecisionInput {
    Objects.requireNonNull(policyId, "policyId must not be null");
    Objects.requireNonNull(reviewId, "reviewId must not be null");
    Objects.requireNonNull(reviewer, "reviewer must not be null");
    reasonHash = requireText(reasonHash, "reasonHash");
    idempotencyKey = requireText(idempotencyKey, "idempotencyKey");
  }

  private static String requireText(String value, String name) {
    Objects.requireNonNull(value, name + " must not be null");
    if (value.isBlank()) {
      throw new IllegalArgumentException(name + " must not be blank");
    }
    return value;
  }
}
