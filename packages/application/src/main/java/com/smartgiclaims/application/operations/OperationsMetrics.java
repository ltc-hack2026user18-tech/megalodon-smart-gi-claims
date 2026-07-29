package com.smartgiclaims.application.operations;

import java.time.Instant;
import java.util.Objects;

public record OperationsMetrics(
    long policies,
    long finalizedOperations,
    long rejectedOperations,
    long pendingOperations,
    long authorizedClaims,
    long deniedClaims,
    long reviewRequests,
    long reviewDecisions,
    long payoutAttempts,
    long successfulPayouts,
    long failedPayouts,
    long duplicateRejections,
    long observationToDecisionAverageMilliseconds,
    long decisionToSettlementAverageMilliseconds,
    long uniqueObservationClaims,
    long straightThroughEligibleClaims,
    int straightThroughRateBasisPoints,
    Instant measuredAt) {
  public OperationsMetrics {
    if (policies < 0
        || finalizedOperations < 0
        || rejectedOperations < 0
        || pendingOperations < 0
        || authorizedClaims < 0
        || deniedClaims < 0
        || reviewRequests < 0
        || reviewDecisions < 0
        || payoutAttempts < 0
        || successfulPayouts < 0
        || failedPayouts < 0
        || duplicateRejections < 0
        || observationToDecisionAverageMilliseconds < 0
        || decisionToSettlementAverageMilliseconds < 0
        || uniqueObservationClaims < 0
        || straightThroughEligibleClaims < 0
        || straightThroughRateBasisPoints < 0
        || straightThroughRateBasisPoints > 10_000) {
      throw new IllegalArgumentException("metrics must be within valid ranges");
    }
    Objects.requireNonNull(measuredAt, "measuredAt must not be null");
  }
}
