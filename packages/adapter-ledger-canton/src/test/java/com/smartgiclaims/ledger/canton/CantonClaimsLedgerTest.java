package com.smartgiclaims.ledger.canton;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smartgiclaims.application.DuplicatePolicyException;
import com.smartgiclaims.application.IdempotencyConflictException;
import com.smartgiclaims.application.port.ledger.IssuePolicyCommand;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CantonClaimsLedgerTest {
  private static final Instant NOW = Instant.parse("2026-07-26T12:00:00Z");
  private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
  private static final ActorRef ISSUER = new ActorRef("insurer:test");
  private static final ActorRef POLICYHOLDER = new ActorRef("customer:test");
  private static final ActorRef ORACLE = new ActorRef("oracle:test");
  private static final ActorRef REVIEWER_ONE = new ActorRef("reviewer:one");
  private static final ActorRef REVIEWER_TWO = new ActorRef("reviewer:two");
  private static final ActorRef PAYOUT_OPERATOR = new ActorRef("payout:test");

  @Test
  void reportsCantonCapabilitiesAndHealthyVersionService() {
    CantonClaimsLedger ledger = new CantonClaimsLedger(() -> "3.5.10", CLOCK);

    var capabilities = ledger.capabilities();
    var health = ledger.healthCheck();

    assertTrue(capabilities.selectiveDisclosure());
    assertTrue(capabilities.eventStream());
    assertTrue(capabilities.ledgerTime());
    assertTrue(capabilities.nativeMultiPartyAuthorization());
    assertTrue(capabilities.localExactRuntime());
    assertFalse(capabilities.cryptographicInclusionProof());
    assertTrue(health.available());
  }

  @Test
  void reportsUnavailableWhenVersionServiceFails() {
    CantonClaimsLedger ledger =
        new CantonClaimsLedger(
            () -> {
              throw new IllegalStateException("unreachable");
            },
            CLOCK);

    assertFalse(ledger.healthCheck().available());
  }

  @Test
  void issuesPolicyWithStableReferencesAndReadsCommittedState() {
    FakeCantonLedgerClient client = new FakeCantonLedgerClient();
    CantonClaimsLedger ledger = ledger(client);
    IssuePolicyCommand command = command("issue-1", "sha256:metadata-1");

    var submission = ledger.issuePolicy(command);
    var operation = ledger.getOperation(submission.operationRef());
    var state = ledger.getPolicyState(operation.policyRef().orElseThrow());

    assertEquals("canton:update:update-1", submission.operationRef().value());
    assertEquals(
        "canton:policy:" + command.policyId().value(), operation.policyRef().orElseThrow().value());
    assertEquals(PolicyStatus.ACTIVE, state.policyStatus());
    assertEquals(ReasonCode.POLICY_ACTIVE, state.reasonCode());
    assertEquals("issuer::test", client.lastCreation.issuerParty());
    assertEquals("policyholder::test", client.lastCreation.policyholderParty());
    assertEquals(
        List.of("reviewer-one::test", "reviewer-two::test"), client.lastCreation.reviewerParties());
  }

  @Test
  void replaysSameCommandAndRejectsChangedReuseOrDuplicatePolicy() {
    FakeCantonLedgerClient client = new FakeCantonLedgerClient();
    CantonClaimsLedger ledger = ledger(client);
    IssuePolicyCommand command = command("issue-1", "sha256:metadata-1");

    var first = ledger.issuePolicy(command);
    var replay = ledger.issuePolicy(command);

    assertEquals(first, replay);
    assertEquals(1, client.submissions);
    assertThrows(
        IdempotencyConflictException.class,
        () -> ledger.issuePolicy(command("issue-1", "sha256:changed")));
    assertThrows(
        DuplicatePolicyException.class,
        () -> ledger.issuePolicy(command("issue-2", "sha256:metadata-1")));
  }

  @Test
  void executesGovernedClaimReviewAndSettlementLifecycle() {
    FakeCantonLedgerClient client = new FakeCantonLedgerClient();
    CantonClaimsLedger ledger = ledger(client);
    IssuePolicyCommand policy = command("issue-1", "sha256:metadata-1");
    ledger.issuePolicy(policy);
    ObservationCommand observation =
        new ObservationCommand(
            policy.policyId(),
            ORACLE,
            "weather-event-1",
            NOW,
            20,
            "sha256:weather-event-1",
            "observe-1");

    var denied = ledger.submitObservation(observation);
    client.rejectNext(ReasonCode.DUPLICATE_EVENT);
    var duplicate =
        ledger.submitObservation(
            new ObservationCommand(
                policy.policyId(),
                ORACLE,
                observation.eventId(),
                observation.observedAt(),
                observation.rainfallMillimetres(),
                observation.sourceHash(),
                "observe-duplicate"));
    ReviewId reviewId = new ReviewId(UUID.fromString("00000000-0000-0000-0000-000000000010"));
    var review =
        ledger.requestReview(
            new ReviewRequestCommand(
                policy.policyId(), reviewId, POLICYHOLDER, "sha256:review", "review-1", NOW));
    var approval =
        ledger.submitReviewDecision(
            new ReviewDecisionCommand(
                policy.policyId(),
                reviewId,
                REVIEWER_ONE,
                true,
                "sha256:approval",
                "approval-1",
                NOW));
    var failed =
        ledger.recordSettlement(
            new SettlementCommand(
                policy.policyId(),
                new PayoutId(UUID.fromString("00000000-0000-0000-0000-000000000020")),
                PAYOUT_OPERATOR,
                false,
                "sha256:failed",
                "settlement-failed",
                NOW));
    var settled =
        ledger.recordSettlement(
            new SettlementCommand(
                policy.policyId(),
                new PayoutId(UUID.fromString("00000000-0000-0000-0000-000000000021")),
                PAYOUT_OPERATOR,
                true,
                "sha256:settled",
                "settlement-success",
                NOW));
    var state =
        ledger.getPolicyState(
            ledger.getOperation(settled.operationRef()).policyRef().orElseThrow());

    assertEquals(
        ReasonCode.THRESHOLD_NOT_MET,
        ledger.getOperation(denied.operationRef()).reasonCode().orElseThrow());
    assertEquals(
        com.smartgiclaims.application.port.ledger.LedgerOperationState.REJECTED, duplicate.state());
    assertEquals(
        ReasonCode.DUPLICATE_EVENT,
        ledger.getOperation(duplicate.operationRef()).reasonCode().orElseThrow());
    assertEquals(
        ReasonCode.MANUAL_REVIEW_REQUIRED,
        ledger.getOperation(review.operationRef()).reasonCode().orElseThrow());
    assertEquals(
        ReasonCode.REVIEW_APPROVED,
        ledger.getOperation(approval.operationRef()).reasonCode().orElseThrow());
    assertEquals(
        ReasonCode.PAYOUT_FAILED,
        ledger.getOperation(failed.operationRef()).reasonCode().orElseThrow());
    assertEquals(
        ReasonCode.CLAIM_SETTLED,
        ledger.getOperation(settled.operationRef()).reasonCode().orElseThrow());
    assertEquals(PolicyStatus.CLAIMED, state.policyStatus());
    assertEquals(PayoutStatus.CLAIM_SETTLED, state.payoutStatus().orElseThrow());
    var reconciliation = ledger.reconcileKnownOperations(new OperationCursor("0"));
    assertEquals(6, reconciliation.operations().size());
    assertFalse(reconciliation.hasMore());
  }

  private static CantonClaimsLedger ledger(FakeCantonLedgerClient client) {
    Map<ActorRef, String> parties =
        Map.of(
            ISSUER, "issuer::test",
            POLICYHOLDER, "policyholder::test",
            ORACLE, "oracle::test",
            REVIEWER_ONE, "reviewer-one::test",
            REVIEWER_TWO, "reviewer-two::test",
            PAYOUT_OPERATOR, "payout::test");
    return new CantonClaimsLedger(
        client,
        new CantonPartyConfiguration(
            parties, ISSUER, ORACLE, List.of(REVIEWER_ONE, REVIEWER_TWO), PAYOUT_OPERATOR),
        CLOCK);
  }

  private static IssuePolicyCommand command(String idempotencyKey, String metadataHash) {
    return new IssuePolicyCommand(
        new PolicyId(UUID.fromString("00000000-0000-0000-0000-000000000001")),
        ISSUER,
        POLICYHOLDER,
        "weather-income-shield@1",
        new CoverWindow(NOW.minusSeconds(60), NOW.plusSeconds(3600)),
        "location:test",
        50,
        Money.inr(100_000),
        metadataHash,
        idempotencyKey);
  }

  private static final class FakeCantonLedgerClient implements CantonLedgerClient {
    private final Map<String, CantonLedgerTransaction> transactionsByCommand = new HashMap<>();
    private final Map<String, CantonLedgerTransaction> transactionsByUpdate = new HashMap<>();
    private final Map<PolicyId, CantonPolicySnapshot> policies = new HashMap<>();
    private CantonPolicyCreation lastCreation;
    private int submissions;
    private ReasonCode nextRejection;

    @Override
    public String readVersion() {
      return "3.5.10";
    }

    @Override
    public Optional<CantonLedgerTransaction> findTransactionByCommandId(String commandId) {
      return Optional.ofNullable(transactionsByCommand.get(commandId));
    }

    @Override
    public Optional<CantonLedgerTransaction> findTransactionByUpdateId(String updateId) {
      return Optional.ofNullable(transactionsByUpdate.get(updateId));
    }

    @Override
    public Optional<CantonPolicySnapshot> findPolicy(PolicyId policyId) {
      return Optional.ofNullable(policies.get(policyId));
    }

    @Override
    public CantonLedgerTransaction issuePolicy(CantonPolicyCreation creation) {
      lastCreation = creation;
      submissions++;
      CantonPolicySnapshot policy =
          new CantonPolicySnapshot(
              "contract-1",
              creation.command().policyId(),
              PolicyStatus.ACTIVE,
              Optional.empty(),
              Optional.empty(),
              ReasonCode.POLICY_ACTIVE,
              creation.command().productVersion(),
              creation.command().payoutCap(),
              creation.command().locationCommitment(),
              NOW);
      CantonLedgerTransaction transaction =
          new CantonLedgerTransaction(
              "update-1", 1, creation.commandId(), creation.workflowId(), policy, NOW);
      policies.put(policy.policyId(), policy);
      transactionsByCommand.put(transaction.commandId(), transaction);
      transactionsByUpdate.put(transaction.updateId(), transaction);
      return transaction;
    }

    @Override
    public CantonLedgerTransaction submitObservation(
        CantonCommandSubmission<com.smartgiclaims.application.port.ledger.ObservationCommand>
            submission,
        String oracleParty,
        String observationCommandId) {
      rejectIfConfigured(submission.commandId());
      var command = submission.command();
      var reason =
          command.rainfallMillimetres() >= 50
              ? ReasonCode.THRESHOLD_MET
              : ReasonCode.THRESHOLD_NOT_MET;
      var policyStatus =
          reason == ReasonCode.THRESHOLD_MET ? PolicyStatus.CLAIM_IN_PROGRESS : PolicyStatus.ACTIVE;
      var claimStatus =
          reason == ReasonCode.THRESHOLD_MET
              ? com.smartgiclaims.domain.ClaimStatus.CLAIM_AUTHORIZED
              : com.smartgiclaims.domain.ClaimStatus.CLAIM_DENIED;
      return transition(
          submission,
          policyStatus,
          Optional.of(claimStatus),
          Optional.of(com.smartgiclaims.domain.PayoutStatus.NOT_REQUESTED),
          reason);
    }

    @Override
    public CantonLedgerTransaction requestReview(
        CantonCommandSubmission<com.smartgiclaims.application.port.ledger.ReviewRequestCommand>
            submission) {
      rejectIfConfigured(submission.commandId());
      return transition(
          submission,
          PolicyStatus.CLAIM_IN_PROGRESS,
          Optional.of(com.smartgiclaims.domain.ClaimStatus.MANUAL_REVIEW_REQUIRED),
          Optional.of(com.smartgiclaims.domain.PayoutStatus.NOT_REQUESTED),
          ReasonCode.MANUAL_REVIEW_REQUIRED);
    }

    @Override
    public CantonLedgerTransaction submitReviewDecision(
        CantonCommandSubmission<com.smartgiclaims.application.port.ledger.ReviewDecisionCommand>
            submission) {
      rejectIfConfigured(submission.commandId());
      return transition(
          submission,
          PolicyStatus.CLAIM_IN_PROGRESS,
          Optional.of(com.smartgiclaims.domain.ClaimStatus.REVIEW_APPROVED),
          Optional.of(com.smartgiclaims.domain.PayoutStatus.NOT_REQUESTED),
          ReasonCode.REVIEW_APPROVED);
    }

    @Override
    public CantonLedgerTransaction recordSettlement(
        CantonCommandSubmission<com.smartgiclaims.application.port.ledger.SettlementCommand>
            submission) {
      rejectIfConfigured(submission.commandId());
      return transition(
          submission,
          submission.command().succeeded() ? PolicyStatus.CLAIMED : PolicyStatus.CLAIM_IN_PROGRESS,
          submission.policy().claimStatus(),
          Optional.of(
              submission.command().succeeded()
                  ? com.smartgiclaims.domain.PayoutStatus.CLAIM_SETTLED
                  : com.smartgiclaims.domain.PayoutStatus.PAYOUT_FAILED),
          submission.command().succeeded() ? ReasonCode.CLAIM_SETTLED : ReasonCode.PAYOUT_FAILED);
    }

    private <T> CantonLedgerTransaction transition(
        CantonCommandSubmission<T> submission,
        PolicyStatus policyStatus,
        Optional<com.smartgiclaims.domain.ClaimStatus> claimStatus,
        Optional<com.smartgiclaims.domain.PayoutStatus> payoutStatus,
        ReasonCode reasonCode) {
      CantonPolicySnapshot policy =
          new CantonPolicySnapshot(
              "contract-" + (submissions + 1),
              submission.policy().policyId(),
              policyStatus,
              claimStatus,
              payoutStatus,
              reasonCode,
              submission.policy().productVersion(),
              submission.policy().payoutAmount(),
              submission.policy().locationCommitment(),
              NOW);
      CantonLedgerTransaction transaction =
          new CantonLedgerTransaction(
              "update-" + (transactionsByUpdate.size() + 1),
              transactionsByUpdate.size() + 1L,
              submission.commandId(),
              submission.workflowId(),
              policy,
              NOW);
      policies.put(policy.policyId(), policy);
      transactionsByCommand.put(transaction.commandId(), transaction);
      transactionsByUpdate.put(transaction.updateId(), transaction);
      return transaction;
    }

    @Override
    public CantonReconciliationPage reconcile(long afterOffset, int limit) {
      List<CantonLedgerTransaction> matches =
          transactionsByUpdate.values().stream()
              .filter(transaction -> transaction.offset() > afterOffset)
              .sorted(java.util.Comparator.comparingLong(CantonLedgerTransaction::offset))
              .toList();
      boolean hasMore = matches.size() > limit;
      List<CantonLedgerTransaction> page = hasMore ? matches.subList(0, limit) : matches;
      long nextOffset = page.isEmpty() ? afterOffset : page.getLast().offset();
      return new CantonReconciliationPage(nextOffset, page, hasMore);
    }

    private void rejectNext(ReasonCode reasonCode) {
      nextRejection = reasonCode;
    }

    private void rejectIfConfigured(String commandId) {
      if (nextRejection == null) {
        return;
      }
      ReasonCode rejection = nextRejection;
      nextRejection = null;
      throw new CantonCommandRejectedException(rejection, "rejected for test", null);
    }
  }
}
