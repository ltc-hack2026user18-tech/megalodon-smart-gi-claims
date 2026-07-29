package com.smartgiclaims.api.operations;

import com.smartgiclaims.application.operations.OperationsMetrics;
import java.time.Instant;

record OperationsMetricsResponse(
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
  static OperationsMetricsResponse from(OperationsMetrics metrics) {
    return new OperationsMetricsResponse(
        metrics.policies(),
        metrics.finalizedOperations(),
        metrics.rejectedOperations(),
        metrics.pendingOperations(),
        metrics.authorizedClaims(),
        metrics.deniedClaims(),
        metrics.reviewRequests(),
        metrics.reviewDecisions(),
        metrics.payoutAttempts(),
        metrics.successfulPayouts(),
        metrics.failedPayouts(),
        metrics.duplicateRejections(),
        metrics.observationToDecisionAverageMilliseconds(),
        metrics.decisionToSettlementAverageMilliseconds(),
        metrics.uniqueObservationClaims(),
        metrics.straightThroughEligibleClaims(),
        metrics.straightThroughRateBasisPoints(),
        metrics.measuredAt());
  }
}
