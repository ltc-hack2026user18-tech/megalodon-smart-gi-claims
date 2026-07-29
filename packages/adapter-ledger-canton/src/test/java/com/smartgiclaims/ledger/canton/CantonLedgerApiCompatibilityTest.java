package com.smartgiclaims.ledger.canton;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smartgiclaims.application.port.ledger.IssuePolicyCommand;
import com.smartgiclaims.application.port.ledger.LedgerOperationState;
import com.smartgiclaims.application.port.ledger.ObservationCommand;
import com.smartgiclaims.application.port.ledger.ReviewDecisionCommand;
import com.smartgiclaims.application.port.ledger.ReviewRequestCommand;
import com.smartgiclaims.application.port.ledger.SettlementCommand;
import com.smartgiclaims.conformance.ClaimsLedgerConformance;
import com.smartgiclaims.conformance.ClaimsLedgerConformanceProfile;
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
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class CantonLedgerApiCompatibilityTest {
  @Test
  void buildsThePinnedV2VersionServiceMethod() {
    assertEquals(
        "com.daml.ledger.api.v2.VersionService/GetLedgerApiVersion",
        CantonLedgerApiProbe.versionMethod().getFullMethodName());
  }

  @Test
  void readsTheLivePinnedCantonVersionWhenConfigured() {
    String host = System.getenv("CANTON_LEDGER_API_HOST");
    Assumptions.assumeTrue(host != null && !host.isBlank());
    int port = Integer.parseInt(System.getenv().getOrDefault("CANTON_LEDGER_API_PORT", "5011"));

    String version = CantonLedgerApiProbe.readVersion(host, port, Duration.ofSeconds(15));

    assertTrue(version.contains("3.5.10"), () -> "unexpected Canton version: " + version);
  }

  @Test
  void createsAndReadsAPrivatePolicyWhenConfigured() {
    String host = System.getenv("CANTON_LEDGER_API_HOST");
    String packageId = System.getenv("CANTON_POLICY_PACKAGE_ID");
    String issuer = System.getenv("CANTON_ISSUER_PARTY");
    String policyholder = System.getenv("CANTON_POLICYHOLDER_PARTY");
    String oracle = System.getenv("CANTON_ORACLE_PARTY");
    String reviewerMaker = System.getenv("CANTON_REVIEWER_MAKER_PARTY");
    String reviewerChecker = System.getenv("CANTON_REVIEWER_CHECKER_PARTY");
    String payoutOperator = System.getenv("CANTON_PAYOUT_OPERATOR_PARTY");
    String outsider = System.getenv("CANTON_OUTSIDER_PARTY");
    Assumptions.assumeTrue(
        host != null
            && !host.isBlank()
            && packageId != null
            && issuer != null
            && policyholder != null
            && oracle != null
            && reviewerMaker != null
            && reviewerChecker != null
            && payoutOperator != null
            && outsider != null);
    int port = Integer.parseInt(System.getenv().getOrDefault("CANTON_LEDGER_API_PORT", "5011"));

    var result =
        CantonPolicyRoundTrip.createAndRead(
            host,
            port,
            packageId,
            issuer,
            policyholder,
            oracle,
            reviewerMaker,
            reviewerChecker,
            payoutOperator,
            outsider,
            "java-policy-" + java.util.UUID.randomUUID(),
            Duration.ofSeconds(30));

    assertTrue(result.policyholderVisible());
    assertTrue(!result.outsiderVisible());
  }

  @Test
  void evaluatesThresholdMetAndRejectsDuplicateEventWhenConfigured() {
    String host = System.getenv("CANTON_LEDGER_API_HOST");
    String packageId = System.getenv("CANTON_POLICY_PACKAGE_ID");
    String issuer = System.getenv("CANTON_ISSUER_PARTY");
    String policyholder = System.getenv("CANTON_POLICYHOLDER_PARTY");
    String oracle = System.getenv("CANTON_ORACLE_PARTY");
    String reviewerMaker = System.getenv("CANTON_REVIEWER_MAKER_PARTY");
    String reviewerChecker = System.getenv("CANTON_REVIEWER_CHECKER_PARTY");
    String payoutOperator = System.getenv("CANTON_PAYOUT_OPERATOR_PARTY");
    String outsider = System.getenv("CANTON_OUTSIDER_PARTY");
    Assumptions.assumeTrue(
        host != null
            && !host.isBlank()
            && packageId != null
            && issuer != null
            && policyholder != null
            && oracle != null
            && reviewerMaker != null
            && reviewerChecker != null
            && payoutOperator != null
            && outsider != null);
    int port = Integer.parseInt(System.getenv().getOrDefault("CANTON_LEDGER_API_PORT", "5011"));
    String policyId = "java-observation-policy-" + java.util.UUID.randomUUID();
    var policy =
        CantonPolicyRoundTrip.createAndRead(
            host,
            port,
            packageId,
            issuer,
            policyholder,
            oracle,
            reviewerMaker,
            reviewerChecker,
            payoutOperator,
            outsider,
            policyId,
            Duration.ofSeconds(30));

    var result =
        CantonPolicyRoundTrip.evaluateThresholdMetAndRejectDuplicate(
            host,
            port,
            packageId,
            issuer,
            policyholder,
            oracle,
            policy.contractId(),
            "java-event-" + java.util.UUID.randomUUID(),
            Duration.ofSeconds(30));

    assertEquals("ClaimInProgress", result.policyStatus());
    assertEquals("ClaimAuthorized", result.claimDecision());
    assertEquals("ThresholdMet", result.decisionReason());
    assertEquals(100_000, result.payoutAmountMinorUnits());
    assertEquals(1, result.processedEventIds().size());
    assertTrue(result.duplicateRejected());
  }

  @Test
  void approvesDeniedClaimWithTwoDistinctReviewersWhenConfigured() {
    String host = System.getenv("CANTON_LEDGER_API_HOST");
    String packageId = System.getenv("CANTON_POLICY_PACKAGE_ID");
    String issuer = System.getenv("CANTON_ISSUER_PARTY");
    String policyholder = System.getenv("CANTON_POLICYHOLDER_PARTY");
    String oracle = System.getenv("CANTON_ORACLE_PARTY");
    String reviewerMaker = System.getenv("CANTON_REVIEWER_MAKER_PARTY");
    String reviewerChecker = System.getenv("CANTON_REVIEWER_CHECKER_PARTY");
    String payoutOperator = System.getenv("CANTON_PAYOUT_OPERATOR_PARTY");
    String outsider = System.getenv("CANTON_OUTSIDER_PARTY");
    Assumptions.assumeTrue(
        host != null
            && !host.isBlank()
            && packageId != null
            && issuer != null
            && policyholder != null
            && oracle != null
            && reviewerMaker != null
            && reviewerChecker != null
            && payoutOperator != null
            && outsider != null);
    int port = Integer.parseInt(System.getenv().getOrDefault("CANTON_LEDGER_API_PORT", "5011"));
    var policy =
        CantonPolicyRoundTrip.createAndRead(
            host,
            port,
            packageId,
            issuer,
            policyholder,
            oracle,
            reviewerMaker,
            reviewerChecker,
            payoutOperator,
            outsider,
            "java-review-policy-" + java.util.UUID.randomUUID(),
            Duration.ofSeconds(30));

    var result =
        CantonPolicyRoundTrip.approveDeniedClaimWithMakerChecker(
            host,
            port,
            packageId,
            issuer,
            policyholder,
            oracle,
            reviewerMaker,
            reviewerChecker,
            policy.contractId(),
            "java-review-event-" + java.util.UUID.randomUUID(),
            "java-review-" + java.util.UUID.randomUUID(),
            Duration.ofSeconds(30));

    assertEquals("ClaimInProgress", result.policyStatus());
    assertEquals("ReviewApproved", result.claimDecision());
    assertEquals("ReviewApprovedReason", result.decisionReason());
    assertEquals(2, result.voters().size());
    assertTrue(result.voters().contains(reviewerMaker));
    assertTrue(result.voters().contains(reviewerChecker));
    assertTrue(result.duplicateReviewerRejected());
  }

  @Test
  void recordsPayoutFailureThenSuccessfulRetryWhenConfigured() {
    String host = System.getenv("CANTON_LEDGER_API_HOST");
    String packageId = System.getenv("CANTON_POLICY_PACKAGE_ID");
    String issuer = System.getenv("CANTON_ISSUER_PARTY");
    String policyholder = System.getenv("CANTON_POLICYHOLDER_PARTY");
    String oracle = System.getenv("CANTON_ORACLE_PARTY");
    String reviewerMaker = System.getenv("CANTON_REVIEWER_MAKER_PARTY");
    String reviewerChecker = System.getenv("CANTON_REVIEWER_CHECKER_PARTY");
    String payoutOperator = System.getenv("CANTON_PAYOUT_OPERATOR_PARTY");
    String outsider = System.getenv("CANTON_OUTSIDER_PARTY");
    Assumptions.assumeTrue(
        host != null
            && !host.isBlank()
            && packageId != null
            && issuer != null
            && policyholder != null
            && oracle != null
            && reviewerMaker != null
            && reviewerChecker != null
            && payoutOperator != null
            && outsider != null);
    int port = Integer.parseInt(System.getenv().getOrDefault("CANTON_LEDGER_API_PORT", "5011"));
    var policy =
        CantonPolicyRoundTrip.createAndRead(
            host,
            port,
            packageId,
            issuer,
            policyholder,
            oracle,
            reviewerMaker,
            reviewerChecker,
            payoutOperator,
            outsider,
            "java-settlement-policy-" + java.util.UUID.randomUUID(),
            Duration.ofSeconds(30));
    var observation =
        CantonPolicyRoundTrip.evaluateThresholdMetAndRejectDuplicate(
            host,
            port,
            packageId,
            issuer,
            policyholder,
            oracle,
            policy.contractId(),
            "java-settlement-event-" + java.util.UUID.randomUUID(),
            Duration.ofSeconds(30));

    var result =
        CantonPolicyRoundTrip.failThenSettleAuthorizedClaim(
            host,
            port,
            packageId,
            payoutOperator,
            observation.policyContractId(),
            Duration.ofSeconds(30));

    assertEquals("ClaimInProgress", result.failedPolicyStatus());
    assertEquals("ClaimAuthorized", result.failedClaimDecision());
    assertEquals("PayoutFailed", result.failedPayoutStatus());
    assertEquals("Claimed", result.policyStatus());
    assertEquals("ClaimAuthorized", result.claimDecision());
    assertEquals("ClaimSettled", result.payoutStatus());
    assertEquals("ClaimSettledReason", result.decisionReason());
    assertEquals(2, result.processedPayoutIds().size());
    assertTrue(result.settlementReferenceHash().startsWith("sha256:java-payout-success-"));
    assertTrue(result.duplicatePayoutRejected());
  }

  @Test
  void issuesReadsAndReplaysThroughCantonClaimsLedgerWhenConfigured() {
    String host = System.getenv("CANTON_LEDGER_API_HOST");
    String packageId = System.getenv("CANTON_POLICY_PACKAGE_ID");
    String issuerParty = System.getenv("CANTON_ISSUER_PARTY");
    String policyholderParty = System.getenv("CANTON_POLICYHOLDER_PARTY");
    String oracleParty = System.getenv("CANTON_ORACLE_PARTY");
    String reviewerMakerParty = System.getenv("CANTON_REVIEWER_MAKER_PARTY");
    String reviewerCheckerParty = System.getenv("CANTON_REVIEWER_CHECKER_PARTY");
    String payoutOperatorParty = System.getenv("CANTON_PAYOUT_OPERATOR_PARTY");
    Assumptions.assumeTrue(
        host != null
            && !host.isBlank()
            && packageId != null
            && issuerParty != null
            && policyholderParty != null
            && oracleParty != null
            && reviewerMakerParty != null
            && reviewerCheckerParty != null
            && payoutOperatorParty != null);
    int port = Integer.parseInt(System.getenv().getOrDefault("CANTON_LEDGER_API_PORT", "5011"));
    ActorRef issuer = new ActorRef("insurer:canton-test");
    ActorRef policyholder = new ActorRef("policyholder:canton-test");
    ActorRef oracle = new ActorRef("oracle:canton-test");
    ActorRef reviewerMaker = new ActorRef("reviewer:canton-maker");
    ActorRef reviewerChecker = new ActorRef("reviewer:canton-checker");
    ActorRef payoutOperator = new ActorRef("payout:canton-test");
    CantonPartyConfiguration parties =
        new CantonPartyConfiguration(
            Map.of(
                issuer,
                issuerParty,
                policyholder,
                policyholderParty,
                oracle,
                oracleParty,
                reviewerMaker,
                reviewerMakerParty,
                reviewerChecker,
                reviewerCheckerParty,
                payoutOperator,
                payoutOperatorParty),
            issuer,
            oracle,
            List.of(reviewerMaker, reviewerChecker),
            payoutOperator);
    CantonClaimsLedger ledger =
        new CantonClaimsLedger(
            host,
            port,
            "smart-gi-canton-adapter-test",
            packageId,
            issuerParty,
            Duration.ofSeconds(30),
            parties,
            Clock.systemUTC());
    Instant startsAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    IssuePolicyCommand command =
        new IssuePolicyCommand(
            new PolicyId(UUID.randomUUID()),
            issuer,
            policyholder,
            "weather-income-shield@1",
            new CoverWindow(startsAt, startsAt.plus(7, ChronoUnit.DAYS)),
            "location:canton-adapter-test",
            50,
            Money.inr(100_000),
            "sha256:canton-adapter-test-" + UUID.randomUUID(),
            "canton-adapter-test-" + UUID.randomUUID());

    var submission = ledger.issuePolicy(command);
    var operation = ledger.getOperation(submission.operationRef());
    var state = ledger.getPolicyState(operation.policyRef().orElseThrow());
    var replay = ledger.issuePolicy(command);

    assertEquals(LedgerOperationState.FINALIZED, submission.state());
    assertEquals(submission, replay);
    assertEquals(LedgerOperationState.FINALIZED, operation.state());
    assertEquals(ReasonCode.POLICY_ACTIVE, operation.reasonCode().orElseThrow());
    assertEquals(command.policyId(), state.policyId());
    assertEquals(PolicyStatus.ACTIVE, state.policyStatus());
    assertEquals(ReasonCode.POLICY_ACTIVE, state.reasonCode());
  }

  @Test
  void executesGovernedLifecycleThroughCantonClaimsLedgerWhenConfigured() {
    LiveAdapterFixture fixture = liveAdapterFixture();
    Instant startsAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    PolicyId policyId = new PolicyId(UUID.randomUUID());
    IssuePolicyCommand policy =
        new IssuePolicyCommand(
            policyId,
            fixture.issuer(),
            fixture.policyholder(),
            "weather-income-shield@1",
            new CoverWindow(startsAt, startsAt.plus(7, ChronoUnit.DAYS)),
            "location:canton-lifecycle-test",
            50,
            Money.inr(100_000),
            "sha256:canton-lifecycle-" + UUID.randomUUID(),
            "issue-" + UUID.randomUUID());
    fixture.ledger().issuePolicy(policy);
    String eventId = "event-" + UUID.randomUUID();
    ObservationCommand deniedObservation =
        new ObservationCommand(
            policyId,
            fixture.oracle(),
            eventId,
            startsAt.plus(1, ChronoUnit.HOURS),
            20,
            "sha256:" + eventId,
            "observe-" + UUID.randomUUID());

    var denied = fixture.ledger().submitObservation(deniedObservation);
    var duplicate =
        fixture
            .ledger()
            .submitObservation(
                new ObservationCommand(
                    policyId,
                    fixture.oracle(),
                    eventId,
                    deniedObservation.observedAt(),
                    deniedObservation.rainfallMillimetres(),
                    deniedObservation.sourceHash(),
                    "duplicate-observe-" + UUID.randomUUID()));
    ReviewId reviewId = new ReviewId(UUID.randomUUID());
    var review =
        fixture
            .ledger()
            .requestReview(
                new ReviewRequestCommand(
                    policyId,
                    reviewId,
                    fixture.policyholder(),
                    "sha256:review-" + reviewId.value(),
                    "review-" + UUID.randomUUID(),
                    startsAt.plus(2, ChronoUnit.HOURS)));
    var maker =
        fixture
            .ledger()
            .submitReviewDecision(
                new ReviewDecisionCommand(
                    policyId,
                    reviewId,
                    fixture.reviewerMaker(),
                    true,
                    "sha256:maker-" + reviewId.value(),
                    "maker-" + UUID.randomUUID(),
                    startsAt.plus(3, ChronoUnit.HOURS)));
    var checker =
        fixture
            .ledger()
            .submitReviewDecision(
                new ReviewDecisionCommand(
                    policyId,
                    reviewId,
                    fixture.reviewerChecker(),
                    true,
                    "sha256:checker-" + reviewId.value(),
                    "checker-" + UUID.randomUUID(),
                    startsAt.plus(4, ChronoUnit.HOURS)));
    var failed =
        fixture
            .ledger()
            .recordSettlement(
                new SettlementCommand(
                    policyId,
                    new PayoutId(UUID.randomUUID()),
                    fixture.payoutOperator(),
                    false,
                    "sha256:failed-" + policyId.value(),
                    "failed-" + UUID.randomUUID(),
                    startsAt.plus(5, ChronoUnit.HOURS)));
    var settled =
        fixture
            .ledger()
            .recordSettlement(
                new SettlementCommand(
                    policyId,
                    new PayoutId(UUID.randomUUID()),
                    fixture.payoutOperator(),
                    true,
                    "sha256:settled-" + policyId.value(),
                    "settled-" + UUID.randomUUID(),
                    startsAt.plus(6, ChronoUnit.HOURS)));
    var state =
        fixture
            .ledger()
            .getPolicyState(
                fixture.ledger().getOperation(settled.operationRef()).policyRef().orElseThrow());

    assertEquals(ReasonCode.THRESHOLD_NOT_MET, operationReason(fixture.ledger(), denied));
    assertEquals(LedgerOperationState.REJECTED, duplicate.state());
    assertEquals(ReasonCode.DUPLICATE_EVENT, operationReason(fixture.ledger(), duplicate));
    assertEquals(ReasonCode.MANUAL_REVIEW_REQUIRED, operationReason(fixture.ledger(), review));
    assertEquals(ReasonCode.REVIEW_APPROVAL_RECORDED, operationReason(fixture.ledger(), maker));
    assertEquals(ReasonCode.REVIEW_APPROVED, operationReason(fixture.ledger(), checker));
    assertEquals(ReasonCode.PAYOUT_FAILED, operationReason(fixture.ledger(), failed));
    assertEquals(ReasonCode.CLAIM_SETTLED, operationReason(fixture.ledger(), settled));
    assertEquals(PolicyStatus.CLAIMED, state.policyStatus());
    assertEquals(PayoutStatus.CLAIM_SETTLED, state.payoutStatus().orElseThrow());
  }

  @Test
  void passesSharedGovernedLifecycleConformanceWhenConfigured() {
    LiveAdapterFixture fixture = liveAdapterFixture();
    Instant startsAt = Instant.now().truncatedTo(ChronoUnit.MICROS);

    var report =
        ClaimsLedgerConformance.verifyGovernedLifecycle(
            new ClaimsLedgerConformanceProfile(
                "CANTON",
                fixture.ledger(),
                fixture.issuer(),
                fixture.policyholder(),
                fixture.oracle(),
                fixture.reviewerMaker(),
                fixture.reviewerChecker(),
                fixture.payoutOperator(),
                startsAt));

    assertEquals(7, report.passedScenarios().size());
  }

  private static ReasonCode operationReason(
      CantonClaimsLedger ledger,
      com.smartgiclaims.application.port.ledger.LedgerSubmission submission) {
    return ledger.getOperation(submission.operationRef()).reasonCode().orElseThrow();
  }

  private static LiveAdapterFixture liveAdapterFixture() {
    String host = System.getenv("CANTON_LEDGER_API_HOST");
    String packageId = System.getenv("CANTON_POLICY_PACKAGE_ID");
    String issuerParty = System.getenv("CANTON_ISSUER_PARTY");
    String policyholderParty = System.getenv("CANTON_POLICYHOLDER_PARTY");
    String oracleParty = System.getenv("CANTON_ORACLE_PARTY");
    String reviewerMakerParty = System.getenv("CANTON_REVIEWER_MAKER_PARTY");
    String reviewerCheckerParty = System.getenv("CANTON_REVIEWER_CHECKER_PARTY");
    String payoutOperatorParty = System.getenv("CANTON_PAYOUT_OPERATOR_PARTY");
    Assumptions.assumeTrue(
        host != null
            && !host.isBlank()
            && packageId != null
            && issuerParty != null
            && policyholderParty != null
            && oracleParty != null
            && reviewerMakerParty != null
            && reviewerCheckerParty != null
            && payoutOperatorParty != null);
    int port = Integer.parseInt(System.getenv().getOrDefault("CANTON_LEDGER_API_PORT", "5011"));
    ActorRef issuer = new ActorRef("insurer:canton-lifecycle");
    ActorRef policyholder = new ActorRef("policyholder:canton-lifecycle");
    ActorRef oracle = new ActorRef("oracle:canton-lifecycle");
    ActorRef reviewerMaker = new ActorRef("reviewer:canton-lifecycle-maker");
    ActorRef reviewerChecker = new ActorRef("reviewer:canton-lifecycle-checker");
    ActorRef payoutOperator = new ActorRef("payout:canton-lifecycle");
    CantonPartyConfiguration parties =
        new CantonPartyConfiguration(
            Map.of(
                issuer,
                issuerParty,
                policyholder,
                policyholderParty,
                oracle,
                oracleParty,
                reviewerMaker,
                reviewerMakerParty,
                reviewerChecker,
                reviewerCheckerParty,
                payoutOperator,
                payoutOperatorParty),
            issuer,
            oracle,
            List.of(reviewerMaker, reviewerChecker),
            payoutOperator);
    CantonClaimsLedger ledger =
        new CantonClaimsLedger(
            host,
            port,
            "smart-gi-canton-lifecycle-test",
            packageId,
            issuerParty,
            Duration.ofSeconds(30),
            parties,
            Clock.systemUTC());
    return new LiveAdapterFixture(
        ledger, issuer, policyholder, oracle, reviewerMaker, reviewerChecker, payoutOperator);
  }

  private record LiveAdapterFixture(
      CantonClaimsLedger ledger,
      ActorRef issuer,
      ActorRef policyholder,
      ActorRef oracle,
      ActorRef reviewerMaker,
      ActorRef reviewerChecker,
      ActorRef payoutOperator) {}
}
