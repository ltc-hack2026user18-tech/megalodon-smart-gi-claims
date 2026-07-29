package com.smartgiclaims.ledger.mock;

import com.smartgiclaims.application.DuplicatePolicyException;
import com.smartgiclaims.application.IdempotencyConflictException;
import com.smartgiclaims.application.claim.ObservationCommandFingerprint;
import com.smartgiclaims.application.claim.ReviewDecisionCommandFingerprint;
import com.smartgiclaims.application.claim.ReviewRequestCommandFingerprint;
import com.smartgiclaims.application.payout.SettlementCommandFingerprint;
import com.smartgiclaims.application.policy.IssuePolicyCommandFingerprint;
import com.smartgiclaims.application.port.ledger.ClaimsLedger;
import com.smartgiclaims.application.port.ledger.GovernedPolicyState;
import com.smartgiclaims.application.port.ledger.IssuePolicyCommand;
import com.smartgiclaims.application.port.ledger.LedgerCapabilities;
import com.smartgiclaims.application.port.ledger.LedgerHealth;
import com.smartgiclaims.application.port.ledger.LedgerOperationRef;
import com.smartgiclaims.application.port.ledger.LedgerOperationState;
import com.smartgiclaims.application.port.ledger.LedgerOperationStatus;
import com.smartgiclaims.application.port.ledger.LedgerPolicyRef;
import com.smartgiclaims.application.port.ledger.LedgerSubmission;
import com.smartgiclaims.application.port.ledger.ObservationCommand;
import com.smartgiclaims.application.port.ledger.OperationCursor;
import com.smartgiclaims.application.port.ledger.ReconciliationBatch;
import com.smartgiclaims.application.port.ledger.ReviewDecisionCommand;
import com.smartgiclaims.application.port.ledger.ReviewRequestCommand;
import com.smartgiclaims.application.port.ledger.SettlementCommand;
import com.smartgiclaims.domain.ActorRef;
import com.smartgiclaims.domain.ClaimStatus;
import com.smartgiclaims.domain.PayoutId;
import com.smartgiclaims.domain.PayoutStatus;
import com.smartgiclaims.domain.PolicyId;
import com.smartgiclaims.domain.PolicyStatus;
import com.smartgiclaims.domain.ReasonCode;
import com.smartgiclaims.domain.ReviewId;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class MockClaimsLedger implements ClaimsLedger {
  private static final int RECONCILIATION_BATCH_SIZE = 100;
  private static final LedgerCapabilities CAPABILITIES =
      new LedgerCapabilities(false, false, false, false, false, false);
  private static final ActorRef DEFAULT_ORACLE = new ActorRef("oracle:weather-simulator");
  private static final Set<ActorRef> DEFAULT_REVIEWERS =
      Set.of(new ActorRef("reviewer:maker"), new ActorRef("reviewer:checker"));
  private static final Set<ActorRef> DEFAULT_PAYOUT_OPERATORS =
      Set.of(new ActorRef("payout:operator"));

  private final Clock clock;
  private final Set<ActorRef> authorizedOracles;
  private final Set<ActorRef> authorizedReviewers;
  private final Set<ActorRef> authorizedPayoutOperators;
  private final Map<String, Issuance> issuanceByIdempotencyKey = new ConcurrentHashMap<>();
  private final Map<String, Observation> observationByIdempotencyKey = new ConcurrentHashMap<>();
  private final Map<String, ReviewRequest> reviewRequestByIdempotencyKey =
      new ConcurrentHashMap<>();
  private final Map<String, ReviewDecision> reviewDecisionByIdempotencyKey =
      new ConcurrentHashMap<>();
  private final Map<String, Settlement> settlementByIdempotencyKey = new ConcurrentHashMap<>();
  private final Map<PolicyId, LedgerPolicyRef> referenceByPolicyId = new ConcurrentHashMap<>();
  private final Map<LedgerPolicyRef, PolicyRecord> policies = new ConcurrentHashMap<>();
  private final Map<LedgerOperationRef, LedgerOperationStatus> operations =
      new ConcurrentHashMap<>();

  public MockClaimsLedger() {
    this(Clock.systemUTC(), Set.of(DEFAULT_ORACLE), DEFAULT_REVIEWERS, DEFAULT_PAYOUT_OPERATORS);
  }

  public MockClaimsLedger(Clock clock) {
    this(clock, Set.of(DEFAULT_ORACLE), DEFAULT_REVIEWERS, DEFAULT_PAYOUT_OPERATORS);
  }

  public MockClaimsLedger(Clock clock, Set<ActorRef> authorizedOracles) {
    this(clock, authorizedOracles, DEFAULT_REVIEWERS, DEFAULT_PAYOUT_OPERATORS);
  }

  public MockClaimsLedger(
      Clock clock, Set<ActorRef> authorizedOracles, Set<ActorRef> authorizedReviewers) {
    this(clock, authorizedOracles, authorizedReviewers, DEFAULT_PAYOUT_OPERATORS);
  }

  public MockClaimsLedger(
      Clock clock,
      Set<ActorRef> authorizedOracles,
      Set<ActorRef> authorizedReviewers,
      Set<ActorRef> authorizedPayoutOperators) {
    this.clock = java.util.Objects.requireNonNull(clock, "clock must not be null");
    this.authorizedOracles = Set.copyOf(authorizedOracles);
    this.authorizedReviewers = Set.copyOf(authorizedReviewers);
    this.authorizedPayoutOperators = Set.copyOf(authorizedPayoutOperators);
  }

  @Override
  public LedgerCapabilities capabilities() {
    return CAPABILITIES;
  }

  @Override
  public LedgerHealth healthCheck() {
    return new LedgerHealth(true, "MOCK_LEDGER_AVAILABLE", clock.instant());
  }

  @Override
  public synchronized LedgerSubmission issuePolicy(IssuePolicyCommand command) {
    java.util.Objects.requireNonNull(command, "command must not be null");

    Issuance replay = issuanceByIdempotencyKey.get(command.idempotencyKey());
    if (replay != null) {
      if (!replay.command().equals(command)) {
        throw new IdempotencyConflictException(command.idempotencyKey());
      }
      return replay.submission();
    }

    if (referenceByPolicyId.containsKey(command.policyId())) {
      throw new DuplicatePolicyException(command.policyId());
    }

    Instant now = clock.instant();
    LedgerPolicyRef policyRef = new LedgerPolicyRef("mock:policy:" + command.policyId());
    LedgerOperationRef operationRef =
        new LedgerOperationRef("mock:operation:" + deterministicUuid(command.idempotencyKey()));
    GovernedPolicyState policyState =
        new GovernedPolicyState(
            command.policyId(),
            PolicyStatus.ACTIVE,
            Optional.empty(),
            Optional.empty(),
            ReasonCode.POLICY_ACTIVE,
            command.productVersion(),
            command.payoutCap(),
            now);
    LedgerSubmission submission =
        new LedgerSubmission(operationRef, LedgerOperationState.FINALIZED, now);
    LedgerOperationStatus operation =
        new LedgerOperationStatus(
            operationRef,
            LedgerOperationState.FINALIZED,
            Optional.of(policyRef),
            Optional.of(ReasonCode.POLICY_ACTIVE),
            Optional.of(IssuePolicyCommandFingerprint.sha256(command)),
            now);

    referenceByPolicyId.put(command.policyId(), policyRef);
    policies.put(policyRef, new PolicyRecord(command, policyState));
    operations.put(operationRef, operation);
    issuanceByIdempotencyKey.put(command.idempotencyKey(), new Issuance(command, submission));
    return submission;
  }

  @Override
  public synchronized LedgerSubmission submitObservation(ObservationCommand command) {
    java.util.Objects.requireNonNull(command, "command must not be null");
    Observation replay = observationByIdempotencyKey.get(command.idempotencyKey());
    if (replay != null) {
      if (!replay.command().equals(command)) {
        throw new IdempotencyConflictException(command.idempotencyKey());
      }
      return replay.submission();
    }

    LedgerPolicyRef policyRef = referenceByPolicyId.get(command.policyId());
    if (policyRef == null) {
      throw new NoSuchElementException("policy was not found");
    }
    PolicyRecord policy = policies.get(policyRef);

    if (!authorizedOracles.contains(command.oracle())) {
      return rejectObservation(command, policyRef, ReasonCode.UNAUTHORIZED_ACTOR);
    }
    if (policy.processedEventIds.contains(command.eventId())) {
      return rejectObservation(command, policyRef, ReasonCode.DUPLICATE_EVENT);
    }
    if (!policy.state.policyStatus().equals(PolicyStatus.ACTIVE)) {
      throw new IllegalStateException("policy is not active");
    }
    policy.processedEventIds.add(command.eventId());

    ClaimStatus claimStatus;
    PolicyStatus policyStatus;
    PayoutStatus payoutStatus;
    ReasonCode reasonCode;
    if (!policy.command.coverWindow().contains(command.observedAt())) {
      claimStatus = ClaimStatus.CLAIM_DENIED;
      policyStatus = PolicyStatus.ACTIVE;
      payoutStatus = PayoutStatus.NOT_REQUESTED;
      reasonCode = ReasonCode.OUTSIDE_COVER_WINDOW;
    } else if (command.rainfallMillimetres() >= policy.command.rainfallThresholdMillimetres()) {
      claimStatus = ClaimStatus.CLAIM_AUTHORIZED;
      policyStatus = PolicyStatus.CLAIM_IN_PROGRESS;
      payoutStatus = PayoutStatus.NOT_REQUESTED;
      reasonCode = ReasonCode.THRESHOLD_MET;
    } else {
      claimStatus = ClaimStatus.CLAIM_DENIED;
      policyStatus = PolicyStatus.ACTIVE;
      payoutStatus = PayoutStatus.NOT_REQUESTED;
      reasonCode = ReasonCode.THRESHOLD_NOT_MET;
    }

    Instant now = clock.instant();
    policy.state =
        new GovernedPolicyState(
            command.policyId(),
            policyStatus,
            Optional.of(claimStatus),
            Optional.of(payoutStatus),
            reasonCode,
            policy.command.productVersion(),
            policy.command.payoutCap(),
            now);
    return finalizeObservation(command, policyRef, reasonCode, now);
  }

  @Override
  public synchronized LedgerSubmission requestReview(ReviewRequestCommand command) {
    java.util.Objects.requireNonNull(command, "command must not be null");
    ReviewRequest replay = reviewRequestByIdempotencyKey.get(command.idempotencyKey());
    if (replay != null) {
      if (!replay.command().equals(command)) {
        throw new IdempotencyConflictException(command.idempotencyKey());
      }
      return replay.submission();
    }

    LedgerPolicyRef policyRef = policyReference(command.policyId());
    PolicyRecord policy = policies.get(policyRef);
    if (!policy.command.policyholder().equals(command.policyholder())) {
      return rejectReviewRequest(command, policyRef, ReasonCode.UNAUTHORIZED_ACTOR);
    }
    if (policy.review != null) {
      return rejectReviewRequest(command, policyRef, ReasonCode.REVIEW_ALREADY_REQUESTED);
    }
    if (!policy.state.claimStatus().equals(Optional.of(ClaimStatus.CLAIM_DENIED))) {
      throw new IllegalStateException("only denied claims can be reviewed");
    }

    policy.review = new ReviewRecord(command.reviewId());
    Instant now = clock.instant();
    policy.state =
        new GovernedPolicyState(
            command.policyId(),
            PolicyStatus.CLAIM_IN_PROGRESS,
            Optional.of(ClaimStatus.MANUAL_REVIEW_REQUIRED),
            Optional.of(PayoutStatus.NOT_REQUESTED),
            ReasonCode.MANUAL_REVIEW_REQUIRED,
            policy.command.productVersion(),
            policy.command.payoutCap(),
            now);
    return finalizeReviewRequest(command, policyRef, now);
  }

  @Override
  public synchronized LedgerSubmission submitReviewDecision(ReviewDecisionCommand command) {
    java.util.Objects.requireNonNull(command, "command must not be null");
    ReviewDecision replay = reviewDecisionByIdempotencyKey.get(command.idempotencyKey());
    if (replay != null) {
      if (!replay.command().equals(command)) {
        throw new IdempotencyConflictException(command.idempotencyKey());
      }
      return replay.submission();
    }

    LedgerPolicyRef policyRef = policyReference(command.policyId());
    PolicyRecord policy = policies.get(policyRef);
    if (!authorizedReviewers.contains(command.reviewer())) {
      return rejectReviewDecision(command, policyRef, ReasonCode.UNAUTHORIZED_ACTOR);
    }
    if (policy.review == null || !policy.review.reviewId.equals(command.reviewId())) {
      throw new NoSuchElementException("review was not found");
    }
    if (!policy.state.claimStatus().equals(Optional.of(ClaimStatus.MANUAL_REVIEW_REQUIRED))) {
      throw new IllegalStateException("review is not pending");
    }
    if (!policy.review.voters.add(command.reviewer())) {
      return rejectReviewDecision(command, policyRef, ReasonCode.REVIEWER_ALREADY_VOTED);
    }

    Instant now = clock.instant();
    ReasonCode operationReason;
    if (!command.approved()) {
      policy.state =
          new GovernedPolicyState(
              command.policyId(),
              PolicyStatus.ACTIVE,
              Optional.of(ClaimStatus.REVIEW_DENIED),
              Optional.of(PayoutStatus.NOT_REQUESTED),
              ReasonCode.REVIEW_DENIED,
              policy.command.productVersion(),
              policy.command.payoutCap(),
              now);
      operationReason = ReasonCode.REVIEW_DENIED;
    } else if (policy.review.voters.size() >= 2) {
      policy.state =
          new GovernedPolicyState(
              command.policyId(),
              PolicyStatus.CLAIM_IN_PROGRESS,
              Optional.of(ClaimStatus.REVIEW_APPROVED),
              Optional.of(PayoutStatus.NOT_REQUESTED),
              ReasonCode.REVIEW_APPROVED,
              policy.command.productVersion(),
              policy.command.payoutCap(),
              now);
      operationReason = ReasonCode.REVIEW_APPROVED;
    } else {
      operationReason = ReasonCode.REVIEW_APPROVAL_RECORDED;
    }
    return finalizeReviewDecision(command, policyRef, operationReason, now);
  }

  @Override
  public synchronized LedgerSubmission recordSettlement(SettlementCommand command) {
    java.util.Objects.requireNonNull(command, "command must not be null");
    Settlement replay = settlementByIdempotencyKey.get(command.idempotencyKey());
    if (replay != null) {
      if (!replay.command().equals(command)) {
        throw new IdempotencyConflictException(command.idempotencyKey());
      }
      return replay.submission();
    }

    LedgerPolicyRef policyRef = policyReference(command.policyId());
    PolicyRecord policy = policies.get(policyRef);
    if (!authorizedPayoutOperators.contains(command.operator())) {
      return rejectSettlement(command, policyRef, ReasonCode.UNAUTHORIZED_ACTOR);
    }
    if (policy.processedPayoutIds.contains(command.payoutId())) {
      return rejectSettlement(command, policyRef, ReasonCode.DUPLICATE_PAYOUT);
    }
    boolean authorizedClaim =
        policy.state.claimStatus().equals(Optional.of(ClaimStatus.CLAIM_AUTHORIZED))
            || policy.state.claimStatus().equals(Optional.of(ClaimStatus.REVIEW_APPROVED));
    if (!authorizedClaim
        || policy.state.payoutStatus().equals(Optional.of(PayoutStatus.CLAIM_SETTLED))) {
      throw new IllegalStateException("claim is not eligible for settlement");
    }
    policy.processedPayoutIds.add(command.payoutId());

    Instant now = clock.instant();
    ReasonCode reasonCode;
    if (command.succeeded()) {
      policy.state =
          new GovernedPolicyState(
              command.policyId(),
              PolicyStatus.CLAIMED,
              policy.state.claimStatus(),
              Optional.of(PayoutStatus.CLAIM_SETTLED),
              ReasonCode.CLAIM_SETTLED,
              policy.command.productVersion(),
              policy.command.payoutCap(),
              now);
      reasonCode = ReasonCode.CLAIM_SETTLED;
    } else {
      policy.state =
          new GovernedPolicyState(
              command.policyId(),
              PolicyStatus.CLAIM_IN_PROGRESS,
              policy.state.claimStatus(),
              Optional.of(PayoutStatus.PAYOUT_FAILED),
              ReasonCode.PAYOUT_FAILED,
              policy.command.productVersion(),
              policy.command.payoutCap(),
              now);
      reasonCode = ReasonCode.PAYOUT_FAILED;
    }
    return finalizeSettlement(command, policyRef, reasonCode, now);
  }

  @Override
  public GovernedPolicyState getPolicyState(LedgerPolicyRef policyRef) {
    PolicyRecord policy = policies.get(policyRef);
    if (policy == null) {
      throw new NoSuchElementException("policy was not found");
    }
    return policy.state;
  }

  @Override
  public LedgerOperationStatus getOperation(LedgerOperationRef operationRef) {
    LedgerOperationStatus status = operations.get(operationRef);
    if (status == null) {
      throw new NoSuchElementException("operation was not found");
    }
    return status;
  }

  @Override
  public ReconciliationBatch reconcileKnownOperations(OperationCursor cursor) {
    int start = parseCursor(cursor);
    List<LedgerOperationStatus> ordered =
        operations.values().stream()
            .sorted(Comparator.comparing(status -> status.operationRef().value()))
            .toList();
    int end = Math.min(start + RECONCILIATION_BATCH_SIZE, ordered.size());
    List<LedgerOperationStatus> batch = new ArrayList<>(ordered.subList(start, end));
    return new ReconciliationBatch(
        new OperationCursor(Integer.toString(end)), batch, end < ordered.size());
  }

  private static int parseCursor(OperationCursor cursor) {
    java.util.Objects.requireNonNull(cursor, "cursor must not be null");
    try {
      int value = Integer.parseInt(cursor.value());
      if (value < 0) {
        throw new IllegalArgumentException("cursor must not be negative");
      }
      return value;
    } catch (NumberFormatException exception) {
      throw new IllegalArgumentException("cursor must be a non-negative integer", exception);
    }
  }

  private LedgerPolicyRef policyReference(PolicyId policyId) {
    LedgerPolicyRef policyRef = referenceByPolicyId.get(policyId);
    if (policyRef == null) {
      throw new NoSuchElementException("policy was not found");
    }
    return policyRef;
  }

  private static UUID deterministicUuid(String idempotencyKey) {
    return UUID.nameUUIDFromBytes(
        ("issue_policy:" + idempotencyKey).getBytes(java.nio.charset.StandardCharsets.UTF_8));
  }

  private LedgerSubmission finalizeObservation(
      ObservationCommand command, LedgerPolicyRef policyRef, ReasonCode reasonCode, Instant now) {
    LedgerOperationRef operationRef =
        new LedgerOperationRef(
            "mock:operation:"
                + deterministicUuid("submit_observation:" + command.idempotencyKey()));
    LedgerSubmission submission =
        new LedgerSubmission(operationRef, LedgerOperationState.FINALIZED, now);
    operations.put(
        operationRef,
        new LedgerOperationStatus(
            operationRef,
            LedgerOperationState.FINALIZED,
            Optional.of(policyRef),
            Optional.of(reasonCode),
            Optional.of(ObservationCommandFingerprint.sha256(command)),
            now));
    observationByIdempotencyKey.put(command.idempotencyKey(), new Observation(command, submission));
    return submission;
  }

  private LedgerSubmission rejectObservation(
      ObservationCommand command, LedgerPolicyRef policyRef, ReasonCode reasonCode) {
    Instant now = clock.instant();
    LedgerOperationRef operationRef =
        new LedgerOperationRef(
            "mock:operation:"
                + deterministicUuid("submit_observation:" + command.idempotencyKey()));
    LedgerSubmission submission =
        new LedgerSubmission(operationRef, LedgerOperationState.REJECTED, now);
    operations.put(
        operationRef,
        new LedgerOperationStatus(
            operationRef,
            LedgerOperationState.REJECTED,
            Optional.of(policyRef),
            Optional.of(reasonCode),
            Optional.of(ObservationCommandFingerprint.sha256(command)),
            now));
    observationByIdempotencyKey.put(command.idempotencyKey(), new Observation(command, submission));
    return submission;
  }

  private LedgerSubmission finalizeReviewRequest(
      ReviewRequestCommand command, LedgerPolicyRef policyRef, Instant now) {
    LedgerOperationRef operationRef =
        new LedgerOperationRef(
            "mock:operation:" + deterministicUuid("request_review:" + command.idempotencyKey()));
    LedgerSubmission submission =
        new LedgerSubmission(operationRef, LedgerOperationState.FINALIZED, now);
    operations.put(
        operationRef,
        new LedgerOperationStatus(
            operationRef,
            LedgerOperationState.FINALIZED,
            Optional.of(policyRef),
            Optional.of(ReasonCode.MANUAL_REVIEW_REQUIRED),
            Optional.of(ReviewRequestCommandFingerprint.sha256(command)),
            now));
    reviewRequestByIdempotencyKey.put(
        command.idempotencyKey(), new ReviewRequest(command, submission));
    return submission;
  }

  private LedgerSubmission rejectReviewRequest(
      ReviewRequestCommand command, LedgerPolicyRef policyRef, ReasonCode reasonCode) {
    Instant now = clock.instant();
    LedgerOperationRef operationRef =
        new LedgerOperationRef(
            "mock:operation:" + deterministicUuid("request_review:" + command.idempotencyKey()));
    LedgerSubmission submission =
        new LedgerSubmission(operationRef, LedgerOperationState.REJECTED, now);
    operations.put(
        operationRef,
        new LedgerOperationStatus(
            operationRef,
            LedgerOperationState.REJECTED,
            Optional.of(policyRef),
            Optional.of(reasonCode),
            Optional.of(ReviewRequestCommandFingerprint.sha256(command)),
            now));
    reviewRequestByIdempotencyKey.put(
        command.idempotencyKey(), new ReviewRequest(command, submission));
    return submission;
  }

  private LedgerSubmission finalizeReviewDecision(
      ReviewDecisionCommand command,
      LedgerPolicyRef policyRef,
      ReasonCode reasonCode,
      Instant now) {
    LedgerOperationRef operationRef =
        new LedgerOperationRef(
            "mock:operation:"
                + deterministicUuid("submit_review_decision:" + command.idempotencyKey()));
    LedgerSubmission submission =
        new LedgerSubmission(operationRef, LedgerOperationState.FINALIZED, now);
    operations.put(
        operationRef,
        new LedgerOperationStatus(
            operationRef,
            LedgerOperationState.FINALIZED,
            Optional.of(policyRef),
            Optional.of(reasonCode),
            Optional.of(ReviewDecisionCommandFingerprint.sha256(command)),
            now));
    reviewDecisionByIdempotencyKey.put(
        command.idempotencyKey(), new ReviewDecision(command, submission));
    return submission;
  }

  private LedgerSubmission rejectReviewDecision(
      ReviewDecisionCommand command, LedgerPolicyRef policyRef, ReasonCode reasonCode) {
    Instant now = clock.instant();
    LedgerOperationRef operationRef =
        new LedgerOperationRef(
            "mock:operation:"
                + deterministicUuid("submit_review_decision:" + command.idempotencyKey()));
    LedgerSubmission submission =
        new LedgerSubmission(operationRef, LedgerOperationState.REJECTED, now);
    operations.put(
        operationRef,
        new LedgerOperationStatus(
            operationRef,
            LedgerOperationState.REJECTED,
            Optional.of(policyRef),
            Optional.of(reasonCode),
            Optional.of(ReviewDecisionCommandFingerprint.sha256(command)),
            now));
    reviewDecisionByIdempotencyKey.put(
        command.idempotencyKey(), new ReviewDecision(command, submission));
    return submission;
  }

  private LedgerSubmission finalizeSettlement(
      SettlementCommand command, LedgerPolicyRef policyRef, ReasonCode reasonCode, Instant now) {
    LedgerOperationRef operationRef =
        new LedgerOperationRef(
            "mock:operation:" + deterministicUuid("record_settlement:" + command.idempotencyKey()));
    LedgerSubmission submission =
        new LedgerSubmission(operationRef, LedgerOperationState.FINALIZED, now);
    operations.put(
        operationRef,
        new LedgerOperationStatus(
            operationRef,
            LedgerOperationState.FINALIZED,
            Optional.of(policyRef),
            Optional.of(reasonCode),
            Optional.of(SettlementCommandFingerprint.sha256(command)),
            now));
    settlementByIdempotencyKey.put(command.idempotencyKey(), new Settlement(command, submission));
    return submission;
  }

  private LedgerSubmission rejectSettlement(
      SettlementCommand command, LedgerPolicyRef policyRef, ReasonCode reasonCode) {
    Instant now = clock.instant();
    LedgerOperationRef operationRef =
        new LedgerOperationRef(
            "mock:operation:" + deterministicUuid("record_settlement:" + command.idempotencyKey()));
    LedgerSubmission submission =
        new LedgerSubmission(operationRef, LedgerOperationState.REJECTED, now);
    operations.put(
        operationRef,
        new LedgerOperationStatus(
            operationRef,
            LedgerOperationState.REJECTED,
            Optional.of(policyRef),
            Optional.of(reasonCode),
            Optional.of(SettlementCommandFingerprint.sha256(command)),
            now));
    settlementByIdempotencyKey.put(command.idempotencyKey(), new Settlement(command, submission));
    return submission;
  }

  private static UnsupportedOperationException unsupported(String operation) {
    return new UnsupportedOperationException(
        operation + " is not implemented in the current mock slice");
  }

  private record Issuance(IssuePolicyCommand command, LedgerSubmission submission) {}

  private record Observation(ObservationCommand command, LedgerSubmission submission) {}

  private record ReviewRequest(ReviewRequestCommand command, LedgerSubmission submission) {}

  private record ReviewDecision(ReviewDecisionCommand command, LedgerSubmission submission) {}

  private record Settlement(SettlementCommand command, LedgerSubmission submission) {}

  private static final class PolicyRecord {
    private final IssuePolicyCommand command;
    private final Set<String> processedEventIds = new HashSet<>();
    private final Set<PayoutId> processedPayoutIds = new HashSet<>();
    private GovernedPolicyState state;
    private ReviewRecord review;

    private PolicyRecord(IssuePolicyCommand command, GovernedPolicyState state) {
      this.command = command;
      this.state = state;
    }
  }

  private static final class ReviewRecord {
    private final ReviewId reviewId;
    private final Set<ActorRef> voters = new HashSet<>();

    private ReviewRecord(ReviewId reviewId) {
      this.reviewId = reviewId;
    }
  }
}
