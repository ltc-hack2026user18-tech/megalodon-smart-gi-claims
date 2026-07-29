package com.smartgiclaims.conformance;

import com.smartgiclaims.application.port.ledger.IssuePolicyCommand;
import com.smartgiclaims.application.port.ledger.LedgerOperationState;
import com.smartgiclaims.application.port.ledger.ObservationCommand;
import com.smartgiclaims.application.port.ledger.ReviewDecisionCommand;
import com.smartgiclaims.application.port.ledger.ReviewRequestCommand;
import com.smartgiclaims.application.port.ledger.SettlementCommand;
import com.smartgiclaims.domain.ClaimStatus;
import com.smartgiclaims.domain.CoverWindow;
import com.smartgiclaims.domain.Money;
import com.smartgiclaims.domain.PayoutId;
import com.smartgiclaims.domain.PayoutStatus;
import com.smartgiclaims.domain.PolicyId;
import com.smartgiclaims.domain.PolicyStatus;
import com.smartgiclaims.domain.ReasonCode;
import com.smartgiclaims.domain.ReviewId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.UUID;

public final class ClaimsLedgerConformance {
  private ClaimsLedgerConformance() {}

  public static LedgerConformanceReport verifyGovernedLifecycle(
      ClaimsLedgerConformanceProfile profile) {
    var ledger = profile.ledger();
    PolicyId policyId = new PolicyId(UUID.randomUUID());
    String run = UUID.randomUUID().toString();
    IssuePolicyCommand policy =
        new IssuePolicyCommand(
            policyId,
            profile.issuer(),
            profile.policyholder(),
            "weather-income-shield@1",
            new CoverWindow(profile.startsAt(), profile.startsAt().plus(7, ChronoUnit.DAYS)),
            "location:conformance",
            50,
            Money.inr(100_000),
            "sha256:conformance-" + run,
            "issue-" + run);
    ArrayList<String> passed = new ArrayList<>();

    var issuance = ledger.issuePolicy(policy);
    requireEqual(LedgerOperationState.FINALIZED, issuance.state(), "issuance finality");
    requireEqual(issuance, ledger.issuePolicy(policy), "issuance replay");
    passed.add("ISSUE_AND_REPLAY");

    String eventId = "event-" + run;
    ObservationCommand observation =
        new ObservationCommand(
            policyId,
            profile.oracle(),
            eventId,
            profile.startsAt().plus(1, ChronoUnit.HOURS),
            20,
            "sha256:" + eventId,
            "observe-" + run);
    var denied = ledger.submitObservation(observation);
    requireEqual(ReasonCode.THRESHOLD_NOT_MET, reason(ledger, denied), "denial reason");
    passed.add("BELOW_THRESHOLD_DENIAL");

    var duplicate =
        ledger.submitObservation(
            new ObservationCommand(
                policyId,
                profile.oracle(),
                eventId,
                observation.observedAt(),
                observation.rainfallMillimetres(),
                observation.sourceHash(),
                "duplicate-" + run));
    requireEqual(LedgerOperationState.REJECTED, duplicate.state(), "duplicate state");
    requireEqual(ReasonCode.DUPLICATE_EVENT, reason(ledger, duplicate), "duplicate reason");
    passed.add("DUPLICATE_EVENT_REJECTION");

    ReviewId reviewId = new ReviewId(UUID.randomUUID());
    var review =
        ledger.requestReview(
            new ReviewRequestCommand(
                policyId,
                reviewId,
                profile.policyholder(),
                "sha256:review-" + run,
                "review-" + run,
                profile.startsAt().plus(2, ChronoUnit.HOURS)));
    requireEqual(ReasonCode.MANUAL_REVIEW_REQUIRED, reason(ledger, review), "review request");
    passed.add("POLICYHOLDER_REVIEW");

    var maker =
        ledger.submitReviewDecision(
            reviewDecision(
                profile, policyId, reviewId, profile.reviewerMaker(), "maker-" + run, 3));
    requireEqual(ReasonCode.REVIEW_APPROVAL_RECORDED, reason(ledger, maker), "maker vote");
    var checker =
        ledger.submitReviewDecision(
            reviewDecision(
                profile, policyId, reviewId, profile.reviewerChecker(), "checker-" + run, 4));
    requireEqual(ReasonCode.REVIEW_APPROVED, reason(ledger, checker), "checker vote");
    passed.add("TWO_REVIEWER_APPROVAL");

    var failed = ledger.recordSettlement(settlement(profile, policyId, false, "failed-" + run, 5));
    requireEqual(ReasonCode.PAYOUT_FAILED, reason(ledger, failed), "failed payout");
    var settled = ledger.recordSettlement(settlement(profile, policyId, true, "settled-" + run, 6));
    requireEqual(ReasonCode.CLAIM_SETTLED, reason(ledger, settled), "settled payout");
    passed.add("PAYOUT_FAILURE_AND_RETRY");

    var operation = ledger.getOperation(settled.operationRef());
    var state = ledger.getPolicyState(operation.policyRef().orElseThrow());
    requireEqual(PolicyStatus.CLAIMED, state.policyStatus(), "final policy state");
    requireEqual(
        ClaimStatus.REVIEW_APPROVED, state.claimStatus().orElseThrow(), "final claim state");
    requireEqual(
        PayoutStatus.CLAIM_SETTLED, state.payoutStatus().orElseThrow(), "final payout state");
    passed.add("FINAL_STATE_QUERY");

    return new LedgerConformanceReport(profile.backend(), passed);
  }

  private static ReviewDecisionCommand reviewDecision(
      ClaimsLedgerConformanceProfile profile,
      PolicyId policyId,
      ReviewId reviewId,
      com.smartgiclaims.domain.ActorRef reviewer,
      String idempotencyKey,
      int hours) {
    return new ReviewDecisionCommand(
        policyId,
        reviewId,
        reviewer,
        true,
        "sha256:" + idempotencyKey,
        idempotencyKey,
        profile.startsAt().plus(hours, ChronoUnit.HOURS));
  }

  private static SettlementCommand settlement(
      ClaimsLedgerConformanceProfile profile,
      PolicyId policyId,
      boolean succeeded,
      String idempotencyKey,
      int hours) {
    return new SettlementCommand(
        policyId,
        new PayoutId(UUID.randomUUID()),
        profile.payoutOperator(),
        succeeded,
        "sha256:" + idempotencyKey,
        idempotencyKey,
        profile.startsAt().plus(hours, ChronoUnit.HOURS));
  }

  private static ReasonCode reason(
      com.smartgiclaims.application.port.ledger.ClaimsLedger ledger,
      com.smartgiclaims.application.port.ledger.LedgerSubmission submission) {
    return ledger.getOperation(submission.operationRef()).reasonCode().orElseThrow();
  }

  private static void requireEqual(Object expected, Object actual, String label) {
    if (!expected.equals(actual)) {
      throw new AssertionError(label + ": expected " + expected + ", received " + actual);
    }
  }
}
