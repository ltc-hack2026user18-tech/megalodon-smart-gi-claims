package com.smartgiclaims.ledger.mock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smartgiclaims.application.DuplicatePolicyException;
import com.smartgiclaims.application.IdempotencyConflictException;
import com.smartgiclaims.application.port.ledger.GovernedPolicyState;
import com.smartgiclaims.application.port.ledger.IssuePolicyCommand;
import com.smartgiclaims.application.port.ledger.LedgerOperationState;
import com.smartgiclaims.application.port.ledger.LedgerPolicyRef;
import com.smartgiclaims.application.port.ledger.LedgerSubmission;
import com.smartgiclaims.application.port.ledger.ObservationCommand;
import com.smartgiclaims.application.port.ledger.OperationCursor;
import com.smartgiclaims.application.port.ledger.ReviewDecisionCommand;
import com.smartgiclaims.application.port.ledger.ReviewRequestCommand;
import com.smartgiclaims.application.port.ledger.SettlementCommand;
import com.smartgiclaims.domain.ActorRef;
import com.smartgiclaims.domain.CoverWindow;
import com.smartgiclaims.domain.Money;
import com.smartgiclaims.domain.PayoutId;
import com.smartgiclaims.domain.PayoutStatus;
import com.smartgiclaims.domain.PolicyId;
import com.smartgiclaims.domain.PolicyStatus;
import com.smartgiclaims.domain.ReasonCode;
import com.smartgiclaims.domain.ReviewId;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MockClaimsLedgerTest {
  private static final Instant NOW = Instant.parse("2026-07-26T00:00:00Z");
  private MockClaimsLedger ledger;

  @BeforeEach
  void setUp() {
    ledger = new MockClaimsLedger(Clock.fixed(NOW, ZoneOffset.UTC));
  }

  @Test
  void issuesAnActivePolicyAndFinalizedOperation() {
    IssuePolicyCommand command = command("issue-policy-1", "metadata:one");

    LedgerSubmission submission = ledger.issuePolicy(command);

    assertEquals(LedgerOperationState.FINALIZED, submission.state());
    assertEquals(NOW, submission.submittedAt());
    GovernedPolicyState state =
        ledger.getPolicyState(new LedgerPolicyRef("mock:policy:" + command.policyId()));
    assertEquals(PolicyStatus.ACTIVE, state.policyStatus());
    assertEquals(ReasonCode.POLICY_ACTIVE, state.reasonCode());
    assertEquals(
        LedgerOperationState.FINALIZED, ledger.getOperation(submission.operationRef()).state());
    assertEquals(
        "mock:policy:" + command.policyId(),
        ledger.getOperation(submission.operationRef()).policyRef().orElseThrow().value());
    assertTrue(ledger.healthCheck().available());
  }

  @Test
  void returnsTheOriginalSubmissionForAnIdenticalReplay() {
    IssuePolicyCommand command = command("issue-policy-1", "metadata:one");

    LedgerSubmission first = ledger.issuePolicy(command);
    LedgerSubmission replay = ledger.issuePolicy(command);

    assertSame(first, replay);
    assertEquals(1, ledger.reconcileKnownOperations(new OperationCursor("0")).operations().size());
  }

  @Test
  void rejectsIdempotencyKeyReuseWithDifferentContent() {
    ledger.issuePolicy(command("issue-policy-1", "metadata:one"));

    IdempotencyConflictException exception =
        assertThrows(
            IdempotencyConflictException.class,
            () -> ledger.issuePolicy(command("issue-policy-1", "metadata:changed")));

    assertEquals(
        "idempotency key was reused with different content: issue-policy-1",
        exception.getMessage());
  }

  @Test
  void rejectsDuplicatePolicyIssuanceWithANewKey() {
    IssuePolicyCommand first = command("issue-policy-1", "metadata:one");
    IssuePolicyCommand duplicate = command("issue-policy-2", "metadata:one");

    ledger.issuePolicy(first);

    assertThrows(DuplicatePolicyException.class, () -> ledger.issuePolicy(duplicate));
  }

  @Test
  void authorizesThresholdMetObservationAndMovesPolicyIntoClaimProgress() {
    IssuePolicyCommand policy = command("issue-policy-1", "metadata:one");
    ledger.issuePolicy(policy);

    LedgerSubmission decision =
        ledger.submitObservation(observation(policy, "event-1", 55, "observe-1"));

    GovernedPolicyState state =
        ledger.getPolicyState(new LedgerPolicyRef("mock:policy:" + policy.policyId()));
    assertEquals(LedgerOperationState.FINALIZED, decision.state());
    assertEquals(PolicyStatus.CLAIM_IN_PROGRESS, state.policyStatus());
    assertEquals(
        com.smartgiclaims.domain.ClaimStatus.CLAIM_AUTHORIZED, state.claimStatus().orElseThrow());
    assertEquals(ReasonCode.THRESHOLD_MET, state.reasonCode());
  }

  @Test
  void deniesBelowThresholdAndRejectsDuplicateEventWithoutChangingDecision() {
    IssuePolicyCommand policy = command("issue-policy-1", "metadata:one");
    ledger.issuePolicy(policy);
    ledger.submitObservation(observation(policy, "event-1", 20, "observe-1"));

    LedgerSubmission duplicate =
        ledger.submitObservation(observation(policy, "event-1", 20, "observe-2"));

    GovernedPolicyState state =
        ledger.getPolicyState(new LedgerPolicyRef("mock:policy:" + policy.policyId()));
    assertEquals(LedgerOperationState.REJECTED, duplicate.state());
    assertEquals(
        ReasonCode.DUPLICATE_EVENT,
        ledger.getOperation(duplicate.operationRef()).reasonCode().orElseThrow());
    assertEquals(ReasonCode.THRESHOLD_NOT_MET, state.reasonCode());
    assertEquals(PolicyStatus.ACTIVE, state.policyStatus());
  }

  @Test
  void rejectsUnauthorizedOracleWithoutChangingPolicyState() {
    IssuePolicyCommand policy = command("issue-policy-1", "metadata:one");
    ledger.issuePolicy(policy);
    ObservationCommand unauthorized =
        new ObservationCommand(
            policy.policyId(),
            new ActorRef("oracle:unauthorized"),
            "event-1",
            NOW.plusSeconds(3600),
            55,
            "sha256:weather-event-1",
            "observe-1");

    LedgerSubmission submission = ledger.submitObservation(unauthorized);

    assertEquals(LedgerOperationState.REJECTED, submission.state());
    assertEquals(
        ReasonCode.UNAUTHORIZED_ACTOR,
        ledger.getOperation(submission.operationRef()).reasonCode().orElseThrow());
    assertEquals(
        ReasonCode.POLICY_ACTIVE,
        ledger
            .getPolicyState(new LedgerPolicyRef("mock:policy:" + policy.policyId()))
            .reasonCode());
  }

  @Test
  void requiresTwoDistinctReviewersAndRejectsTheDuplicateVote() {
    IssuePolicyCommand policy = command("issue-policy-1", "metadata:one");
    ReviewId reviewId = new ReviewId(UUID.fromString("0190f1d0-8e30-7000-8000-000000000010"));
    ledger.issuePolicy(policy);
    ledger.submitObservation(observation(policy, "event-denied", 20, "observe-denied"));
    LedgerSubmission review =
        ledger.requestReview(
            new ReviewRequestCommand(
                policy.policyId(),
                reviewId,
                policy.policyholder(),
                "sha256:review-request",
                "review-request-1",
                NOW.plusSeconds(7200)));

    LedgerSubmission maker =
        ledger.submitReviewDecision(
            reviewDecision(policy, reviewId, "reviewer:maker", "maker-vote-1"));
    LedgerSubmission duplicateMaker =
        ledger.submitReviewDecision(
            reviewDecision(policy, reviewId, "reviewer:maker", "maker-vote-2"));
    LedgerSubmission checker =
        ledger.submitReviewDecision(
            reviewDecision(policy, reviewId, "reviewer:checker", "checker-vote-1"));

    assertEquals(LedgerOperationState.FINALIZED, review.state());
    assertEquals(
        ReasonCode.REVIEW_APPROVAL_RECORDED,
        ledger.getOperation(maker.operationRef()).reasonCode().orElseThrow());
    assertEquals(LedgerOperationState.REJECTED, duplicateMaker.state());
    assertEquals(
        ReasonCode.REVIEWER_ALREADY_VOTED,
        ledger.getOperation(duplicateMaker.operationRef()).reasonCode().orElseThrow());
    assertEquals(
        ReasonCode.REVIEW_APPROVED,
        ledger.getOperation(checker.operationRef()).reasonCode().orElseThrow());
    GovernedPolicyState state =
        ledger.getPolicyState(new LedgerPolicyRef("mock:policy:" + policy.policyId()));
    assertEquals(
        com.smartgiclaims.domain.ClaimStatus.REVIEW_APPROVED, state.claimStatus().orElseThrow());
    assertEquals(PolicyStatus.CLAIM_IN_PROGRESS, state.policyStatus());
  }

  @Test
  void rejectsReviewRequestFromAnotherPolicyholder() {
    IssuePolicyCommand policy = command("issue-policy-1", "metadata:one");
    ledger.issuePolicy(policy);
    ledger.submitObservation(observation(policy, "event-denied", 20, "observe-denied"));

    LedgerSubmission review =
        ledger.requestReview(
            new ReviewRequestCommand(
                policy.policyId(),
                ReviewId.random(),
                new ActorRef("customer:other"),
                "sha256:review-request",
                "review-request-unauthorized",
                NOW.plusSeconds(7200)));

    assertEquals(LedgerOperationState.REJECTED, review.state());
    assertEquals(
        ReasonCode.UNAUTHORIZED_ACTOR,
        ledger.getOperation(review.operationRef()).reasonCode().orElseThrow());
  }

  @Test
  void recordsPayoutFailureThenSuccessfulRetryWithoutDenyingTheClaim() {
    IssuePolicyCommand policy = command("issue-policy-1", "metadata:one");
    ledger.issuePolicy(policy);
    ledger.submitObservation(observation(policy, "event-authorized", 55, "observe-authorized"));
    PayoutId failedPayout = new PayoutId(UUID.fromString("0190f1d0-8e30-7000-8000-000000000020"));
    PayoutId successfulPayout =
        new PayoutId(UUID.fromString("0190f1d0-8e30-7000-8000-000000000021"));

    LedgerSubmission failure =
        ledger.recordSettlement(settlement(policy, failedPayout, false, "settlement-failed-1"));
    GovernedPolicyState failedState =
        ledger.getPolicyState(new LedgerPolicyRef("mock:policy:" + policy.policyId()));
    LedgerSubmission success =
        ledger.recordSettlement(settlement(policy, successfulPayout, true, "settlement-success-1"));
    GovernedPolicyState settledState =
        ledger.getPolicyState(new LedgerPolicyRef("mock:policy:" + policy.policyId()));

    assertEquals(
        ReasonCode.PAYOUT_FAILED,
        ledger.getOperation(failure.operationRef()).reasonCode().orElseThrow());
    assertEquals(
        com.smartgiclaims.domain.ClaimStatus.CLAIM_AUTHORIZED,
        failedState.claimStatus().orElseThrow());
    assertEquals(PayoutStatus.PAYOUT_FAILED, failedState.payoutStatus().orElseThrow());
    assertEquals(
        ReasonCode.CLAIM_SETTLED,
        ledger.getOperation(success.operationRef()).reasonCode().orElseThrow());
    assertEquals(PolicyStatus.CLAIMED, settledState.policyStatus());
    assertEquals(PayoutStatus.CLAIM_SETTLED, settledState.payoutStatus().orElseThrow());
  }

  private static IssuePolicyCommand command(String idempotencyKey, String metadataHash) {
    return new IssuePolicyCommand(
        new PolicyId(UUID.fromString("0190f1d0-8e30-7000-8000-000000000001")),
        new ActorRef("insurer:weather-income-shield"),
        new ActorRef("customer:synthetic-001"),
        "weather-income-shield@1",
        new CoverWindow(
            Instant.parse("2026-07-26T00:00:00Z"), Instant.parse("2026-08-02T00:00:00Z")),
        "location:blr-zone-1",
        50,
        Money.inr(100_000),
        metadataHash,
        idempotencyKey);
  }

  private static ObservationCommand observation(
      IssuePolicyCommand policy, String eventId, int rainfallMillimetres, String idempotencyKey) {
    return new ObservationCommand(
        policy.policyId(),
        new ActorRef("oracle:weather-simulator"),
        eventId,
        NOW.plusSeconds(3600),
        rainfallMillimetres,
        "sha256:" + eventId,
        idempotencyKey);
  }

  private static ReviewDecisionCommand reviewDecision(
      IssuePolicyCommand policy, ReviewId reviewId, String reviewer, String idempotencyKey) {
    return new ReviewDecisionCommand(
        policy.policyId(),
        reviewId,
        new ActorRef(reviewer),
        true,
        "sha256:" + idempotencyKey,
        idempotencyKey,
        NOW.plusSeconds(10_800));
  }

  private static SettlementCommand settlement(
      IssuePolicyCommand policy, PayoutId payoutId, boolean succeeded, String idempotencyKey) {
    return new SettlementCommand(
        policy.policyId(),
        payoutId,
        new ActorRef("payout:operator"),
        succeeded,
        "sha256:" + idempotencyKey,
        idempotencyKey,
        NOW.plusSeconds(14_400));
  }
}
