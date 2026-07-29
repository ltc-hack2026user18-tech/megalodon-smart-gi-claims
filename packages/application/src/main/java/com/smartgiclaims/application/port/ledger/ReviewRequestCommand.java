package com.smartgiclaims.application.port.ledger;

import com.smartgiclaims.domain.ActorRef;
import com.smartgiclaims.domain.PolicyId;
import com.smartgiclaims.domain.ReviewId;
import java.time.Instant;

public record ReviewRequestCommand(
    PolicyId policyId,
    ReviewId reviewId,
    ActorRef policyholder,
    String reasonHash,
    String idempotencyKey,
    Instant requestedAt) {
  public ReviewRequestCommand {
    policyId = LedgerValues.require(policyId, "policyId");
    reviewId = LedgerValues.require(reviewId, "reviewId");
    policyholder = LedgerValues.require(policyholder, "policyholder");
    reasonHash = LedgerValues.requireText(reasonHash, "reasonHash");
    idempotencyKey = LedgerValues.requireText(idempotencyKey, "idempotencyKey");
    requestedAt = LedgerValues.require(requestedAt, "requestedAt");
  }
}
