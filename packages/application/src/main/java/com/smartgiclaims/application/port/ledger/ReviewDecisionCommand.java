package com.smartgiclaims.application.port.ledger;

import com.smartgiclaims.domain.ActorRef;
import com.smartgiclaims.domain.PolicyId;
import com.smartgiclaims.domain.ReviewId;
import java.time.Instant;

public record ReviewDecisionCommand(
    PolicyId policyId,
    ReviewId reviewId,
    ActorRef reviewer,
    boolean approved,
    String reasonHash,
    String idempotencyKey,
    Instant decidedAt) {
  public ReviewDecisionCommand {
    policyId = LedgerValues.require(policyId, "policyId");
    reviewId = LedgerValues.require(reviewId, "reviewId");
    reviewer = LedgerValues.require(reviewer, "reviewer");
    reasonHash = LedgerValues.requireText(reasonHash, "reasonHash");
    idempotencyKey = LedgerValues.requireText(idempotencyKey, "idempotencyKey");
    decidedAt = LedgerValues.require(decidedAt, "decidedAt");
  }
}
