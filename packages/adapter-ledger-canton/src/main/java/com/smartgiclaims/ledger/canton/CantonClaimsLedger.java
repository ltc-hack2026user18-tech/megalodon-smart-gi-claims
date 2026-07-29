package com.smartgiclaims.ledger.canton;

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
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

public final class CantonClaimsLedger implements ClaimsLedger {
  private static final int RECONCILIATION_BATCH_SIZE = 100;
  private static final LedgerCapabilities CAPABILITIES =
      new LedgerCapabilities(true, true, true, true, true, false);

  private final Clock clock;
  private final VersionReader versions;
  private final CantonLedgerClient client;
  private final CantonPartyConfiguration parties;
  private final java.util.Map<String, RejectedOperation> rejectedOperations =
      new ConcurrentHashMap<>();

  public CantonClaimsLedger(String host, int port, Duration timeout, Clock clock) {
    this(() -> CantonLedgerApiProbe.readVersion(host, port, timeout), null, null, clock);
  }

  public CantonClaimsLedger(
      String host,
      int port,
      String applicationId,
      String packageId,
      String readerParty,
      Duration timeout,
      CantonPartyConfiguration parties,
      Clock clock) {
    this(
        new GrpcCantonLedgerClient(
            host,
            port,
            applicationId,
            packageId,
            readerParty,
            List.copyOf(parties.partyIds().values()),
            timeout,
            clock),
        parties,
        clock);
  }

  public static CantonClaimsLedger readOnly(
      String host,
      int port,
      String applicationId,
      String packageId,
      String readerParty,
      Duration timeout,
      Clock clock) {
    return new CantonClaimsLedger(
        new GrpcCantonLedgerClient(
            host, port, applicationId, packageId, readerParty, timeout, clock),
        null,
        clock);
  }

  CantonClaimsLedger(VersionReader versions, Clock clock) {
    this(versions, null, null, clock);
  }

  CantonClaimsLedger(CantonLedgerClient client, CantonPartyConfiguration parties, Clock clock) {
    this(client::readVersion, client, parties, clock);
  }

  private CantonClaimsLedger(
      VersionReader versions,
      CantonLedgerClient client,
      CantonPartyConfiguration parties,
      Clock clock) {
    this.versions = Objects.requireNonNull(versions, "versions must not be null");
    this.client = client;
    this.parties = parties;
    this.clock = Objects.requireNonNull(clock, "clock must not be null");
  }

  @Override
  public LedgerCapabilities capabilities() {
    return CAPABILITIES;
  }

  @Override
  public LedgerHealth healthCheck() {
    try {
      String version = versions.read();
      if (version == null || version.isBlank()) {
        return new LedgerHealth(false, "CANTON_VERSION_UNAVAILABLE", clock.instant());
      }
      return new LedgerHealth(true, "CANTON_LEDGER_AVAILABLE", clock.instant());
    } catch (RuntimeException exception) {
      return new LedgerHealth(false, "CANTON_LEDGER_UNAVAILABLE", clock.instant());
    }
  }

  @Override
  public LedgerSubmission issuePolicy(IssuePolicyCommand command) {
    Objects.requireNonNull(command, "command must not be null");
    requireInr(command);
    String commandId = commandId("issue-policy", command.policyId(), command.idempotencyKey());
    String workflowId = "smartgi:issue-policy:" + IssuePolicyCommandFingerprint.sha256(command);
    Optional<LedgerSubmission> replay = replay(commandId, workflowId, command.idempotencyKey());
    if (replay.isPresent()) {
      return replay.orElseThrow();
    }
    if (client().findPolicy(command.policyId()).isPresent()) {
      throw new DuplicatePolicyException(command.policyId());
    }

    CantonPolicyCreation creation =
        new CantonPolicyCreation(
            command,
            parties().resolve(command.issuer()),
            parties().resolve(command.policyholder()),
            parties().resolve(parties().oracle()),
            parties().reviewers().stream().map(parties()::resolve).toList(),
            parties().resolve(parties().payoutOperator()),
            commandId,
            workflowId);
    return submission(client().issuePolicy(creation));
  }

  @Override
  public LedgerSubmission submitObservation(ObservationCommand command) {
    Objects.requireNonNull(command, "command must not be null");
    String commandId =
        commandId("submit-observation", command.policyId(), command.idempotencyKey());
    String workflowId =
        "smartgi:submit-observation:" + ObservationCommandFingerprint.sha256(command);
    Optional<LedgerSubmission> replay = replay(commandId, workflowId, command.idempotencyKey());
    if (replay.isPresent()) {
      return replay.orElseThrow();
    }
    String oracleParty;
    try {
      oracleParty = parties().resolve(command.oracle());
    } catch (IllegalArgumentException exception) {
      return reject(
          command.policyId(),
          commandId,
          workflowId,
          command.idempotencyKey(),
          com.smartgiclaims.domain.ReasonCode.UNAUTHORIZED_ACTOR,
          ObservationCommandFingerprint.sha256(command));
    }
    return execute(
        command.policyId(),
        commandId,
        workflowId,
        command.idempotencyKey(),
        ObservationCommandFingerprint.sha256(command),
        policy ->
            client()
                .submitObservation(
                    new CantonCommandSubmission<>(
                        command,
                        policy,
                        parties().resolve(parties().issuer()),
                        commandId,
                        workflowId),
                    oracleParty,
                    commandId("create-observation", command.policyId(), command.idempotencyKey())));
  }

  @Override
  public LedgerSubmission requestReview(ReviewRequestCommand command) {
    Objects.requireNonNull(command, "command must not be null");
    String commandId = commandId("request-review", command.policyId(), command.idempotencyKey());
    String workflowId = "smartgi:request-review:" + ReviewRequestCommandFingerprint.sha256(command);
    Optional<LedgerSubmission> replay = replay(commandId, workflowId, command.idempotencyKey());
    if (replay.isPresent()) {
      return replay.orElseThrow();
    }
    String policyholderParty;
    try {
      policyholderParty = parties().resolve(command.policyholder());
    } catch (IllegalArgumentException exception) {
      return reject(
          command.policyId(),
          commandId,
          workflowId,
          command.idempotencyKey(),
          com.smartgiclaims.domain.ReasonCode.UNAUTHORIZED_ACTOR,
          ReviewRequestCommandFingerprint.sha256(command));
    }
    return execute(
        command.policyId(),
        commandId,
        workflowId,
        command.idempotencyKey(),
        ReviewRequestCommandFingerprint.sha256(command),
        policy ->
            client()
                .requestReview(
                    new CantonCommandSubmission<>(
                        command, policy, policyholderParty, commandId, workflowId)));
  }

  @Override
  public LedgerSubmission submitReviewDecision(ReviewDecisionCommand command) {
    Objects.requireNonNull(command, "command must not be null");
    String commandId =
        commandId("submit-review-decision", command.policyId(), command.idempotencyKey());
    String workflowId =
        "smartgi:submit-review-decision:" + ReviewDecisionCommandFingerprint.sha256(command);
    Optional<LedgerSubmission> replay = replay(commandId, workflowId, command.idempotencyKey());
    if (replay.isPresent()) {
      return replay.orElseThrow();
    }
    String reviewerParty;
    try {
      reviewerParty = parties().resolve(command.reviewer());
    } catch (IllegalArgumentException exception) {
      return reject(
          command.policyId(),
          commandId,
          workflowId,
          command.idempotencyKey(),
          com.smartgiclaims.domain.ReasonCode.UNAUTHORIZED_ACTOR,
          ReviewDecisionCommandFingerprint.sha256(command));
    }
    return execute(
        command.policyId(),
        commandId,
        workflowId,
        command.idempotencyKey(),
        ReviewDecisionCommandFingerprint.sha256(command),
        policy ->
            client()
                .submitReviewDecision(
                    new CantonCommandSubmission<>(
                        command, policy, reviewerParty, commandId, workflowId)));
  }

  @Override
  public LedgerSubmission recordSettlement(SettlementCommand command) {
    Objects.requireNonNull(command, "command must not be null");
    String commandId = commandId("record-settlement", command.policyId(), command.idempotencyKey());
    String workflowId = "smartgi:record-settlement:" + SettlementCommandFingerprint.sha256(command);
    Optional<LedgerSubmission> replay = replay(commandId, workflowId, command.idempotencyKey());
    if (replay.isPresent()) {
      return replay.orElseThrow();
    }
    String operatorParty;
    try {
      operatorParty = parties().resolve(command.operator());
    } catch (IllegalArgumentException exception) {
      return reject(
          command.policyId(),
          commandId,
          workflowId,
          command.idempotencyKey(),
          com.smartgiclaims.domain.ReasonCode.UNAUTHORIZED_ACTOR,
          SettlementCommandFingerprint.sha256(command));
    }
    return execute(
        command.policyId(),
        commandId,
        workflowId,
        command.idempotencyKey(),
        SettlementCommandFingerprint.sha256(command),
        policy ->
            client()
                .recordSettlement(
                    new CantonCommandSubmission<>(
                        command, policy, operatorParty, commandId, workflowId)));
  }

  @Override
  public GovernedPolicyState getPolicyState(LedgerPolicyRef policyRef) {
    Objects.requireNonNull(policyRef, "policyRef must not be null");
    return client()
        .findPolicy(policyId(policyRef))
        .map(CantonClaimsLedger::policyState)
        .orElseThrow(() -> new NoSuchElementException("policy was not found"));
  }

  @Override
  public LedgerOperationStatus getOperation(LedgerOperationRef operationRef) {
    Objects.requireNonNull(operationRef, "operationRef must not be null");
    String rejectionPrefix = "canton:rejection:";
    if (operationRef.value().startsWith(rejectionPrefix)) {
      RejectionReference reference = rejectionReference(operationRef);
      RejectedOperation rejection = rejectedOperations.get(reference.commandId());
      if (rejection == null) {
        throw new NoSuchElementException("operation was not found");
      }
      return rejection.status();
    }
    CantonLedgerTransaction transaction =
        client()
            .findTransactionByUpdateId(updateId(operationRef))
            .orElseThrow(() -> new NoSuchElementException("operation was not found"));
    return operationStatus(transaction);
  }

  @Override
  public ReconciliationBatch reconcileKnownOperations(OperationCursor cursor) {
    CantonReconciliationPage page =
        client().reconcile(parseCursor(cursor), RECONCILIATION_BATCH_SIZE);
    return new ReconciliationBatch(
        new OperationCursor(Long.toString(page.nextOffset())),
        page.transactions().stream().map(CantonClaimsLedger::operationStatus).toList(),
        page.hasMore());
  }

  private static UnsupportedOperationException unsupported() {
    return new UnsupportedOperationException("Canton ClaimsLedger operation is not implemented");
  }

  private Optional<LedgerSubmission> replay(
      String commandId, String workflowId, String idempotencyKey) {
    RejectedOperation rejection = rejectedOperations.get(commandId);
    if (rejection != null) {
      if (!rejection.workflowId().equals(workflowId)) {
        throw new IdempotencyConflictException(idempotencyKey);
      }
      return Optional.of(rejection.submission());
    }
    Optional<CantonLedgerTransaction> transaction = client().findTransactionByCommandId(commandId);
    if (transaction.isEmpty()) {
      return Optional.empty();
    }
    if (!transaction.orElseThrow().workflowId().equals(workflowId)) {
      throw new IdempotencyConflictException(idempotencyKey);
    }
    return Optional.of(submission(transaction.orElseThrow()));
  }

  private LedgerSubmission execute(
      com.smartgiclaims.domain.PolicyId policyId,
      String commandId,
      String workflowId,
      String idempotencyKey,
      String resultHash,
      Function<CantonPolicySnapshot, CantonLedgerTransaction> action) {
    CantonPolicySnapshot policy =
        client()
            .findPolicy(policyId)
            .orElseThrow(() -> new NoSuchElementException("policy was not found"));
    try {
      return submission(action.apply(policy));
    } catch (CantonCommandRejectedException exception) {
      return reject(
          policyId, commandId, workflowId, idempotencyKey, exception.reasonCode(), resultHash);
    }
  }

  private LedgerSubmission reject(
      com.smartgiclaims.domain.PolicyId policyId,
      String commandId,
      String workflowId,
      String idempotencyKey,
      com.smartgiclaims.domain.ReasonCode reasonCode,
      String resultHash) {
    LedgerOperationRef operationRef = rejectionRef(policyId, commandId);
    java.time.Instant rejectedAt = clock.instant();
    LedgerSubmission submission =
        new LedgerSubmission(operationRef, LedgerOperationState.REJECTED, rejectedAt);
    LedgerOperationStatus status =
        rejectionStatus(operationRef, policyId, reasonCode, Optional.of(resultHash), rejectedAt);
    RejectedOperation candidate = new RejectedOperation(workflowId, submission, status);
    RejectedOperation existing = rejectedOperations.putIfAbsent(commandId, candidate);
    if (existing == null) {
      return submission;
    }
    if (!existing.workflowId().equals(workflowId)) {
      throw new IdempotencyConflictException(idempotencyKey);
    }
    return existing.submission();
  }

  private CantonLedgerClient client() {
    if (client == null) {
      throw unsupported();
    }
    return client;
  }

  private CantonPartyConfiguration parties() {
    if (parties == null) {
      throw unsupported();
    }
    return parties;
  }

  private static LedgerSubmission submission(CantonLedgerTransaction transaction) {
    return new LedgerSubmission(
        operationRef(transaction.updateId()),
        com.smartgiclaims.application.port.ledger.LedgerOperationState.FINALIZED,
        transaction.recordedAt());
  }

  private static LedgerOperationStatus operationStatus(CantonLedgerTransaction transaction) {
    return new LedgerOperationStatus(
        operationRef(transaction.updateId()),
        com.smartgiclaims.application.port.ledger.LedgerOperationState.FINALIZED,
        Optional.of(policyRef(transaction.policy().policyId())),
        Optional.of(transaction.policy().reasonCode()),
        Optional.of(transaction.updateId()),
        transaction.recordedAt());
  }

  private static GovernedPolicyState policyState(CantonPolicySnapshot snapshot) {
    return new GovernedPolicyState(
        snapshot.policyId(),
        snapshot.policyStatus(),
        snapshot.claimStatus(),
        snapshot.payoutStatus(),
        snapshot.reasonCode(),
        snapshot.productVersion(),
        snapshot.payoutAmount(),
        snapshot.updatedAt());
  }

  private static LedgerPolicyRef policyRef(com.smartgiclaims.domain.PolicyId policyId) {
    return new LedgerPolicyRef("canton:policy:" + policyId.value());
  }

  private static com.smartgiclaims.domain.PolicyId policyId(LedgerPolicyRef policyRef) {
    String prefix = "canton:policy:";
    if (!policyRef.value().startsWith(prefix)) {
      throw new IllegalArgumentException("invalid Canton policy reference");
    }
    try {
      return new com.smartgiclaims.domain.PolicyId(
          UUID.fromString(policyRef.value().substring(prefix.length())));
    } catch (IllegalArgumentException exception) {
      throw new IllegalArgumentException("invalid Canton policy reference", exception);
    }
  }

  private static LedgerOperationRef operationRef(String updateId) {
    return new LedgerOperationRef("canton:update:" + updateId);
  }

  private static String updateId(LedgerOperationRef operationRef) {
    String prefix = "canton:update:";
    if (!operationRef.value().startsWith(prefix)
        || operationRef.value().length() == prefix.length()) {
      throw new IllegalArgumentException("invalid Canton operation reference");
    }
    return operationRef.value().substring(prefix.length());
  }

  private static String commandId(
      String operation, com.smartgiclaims.domain.PolicyId policyId, String idempotencyKey) {
    UUID value =
        UUID.nameUUIDFromBytes(
            ("canton:" + operation + ":" + idempotencyKey).getBytes(StandardCharsets.UTF_8));
    return "smartgi-" + operation + "-" + policyId.value() + "-" + value;
  }

  private static LedgerOperationRef rejectionRef(
      com.smartgiclaims.domain.PolicyId policyId, String commandId) {
    return new LedgerOperationRef("canton:rejection:" + policyId.value() + ":" + commandId);
  }

  private static RejectionReference rejectionReference(LedgerOperationRef operationRef) {
    String prefix = "canton:rejection:";
    String value = operationRef.value().substring(prefix.length());
    int separator = value.indexOf(':');
    if (separator < 1 || separator == value.length() - 1) {
      throw new IllegalArgumentException("invalid Canton rejection reference");
    }
    try {
      return new RejectionReference(
          new com.smartgiclaims.domain.PolicyId(UUID.fromString(value.substring(0, separator))),
          value.substring(separator + 1));
    } catch (IllegalArgumentException exception) {
      throw new IllegalArgumentException("invalid Canton rejection reference", exception);
    }
  }

  private static LedgerOperationStatus rejectionStatus(
      LedgerOperationRef operationRef,
      com.smartgiclaims.domain.PolicyId policyId,
      com.smartgiclaims.domain.ReasonCode reasonCode,
      Optional<String> resultHash,
      java.time.Instant rejectedAt) {
    return new LedgerOperationStatus(
        operationRef,
        LedgerOperationState.REJECTED,
        Optional.of(policyRef(policyId)),
        Optional.of(reasonCode),
        resultHash,
        rejectedAt);
  }

  private static void requireInr(IssuePolicyCommand command) {
    if (!command.payoutCap().currency().getCurrencyCode().equals("INR")) {
      throw new IllegalArgumentException("Canton policy package 0.3.0 supports INR only");
    }
  }

  private static long parseCursor(OperationCursor cursor) {
    Objects.requireNonNull(cursor, "cursor must not be null");
    try {
      long value = Long.parseLong(cursor.value());
      if (value < 0) {
        throw new IllegalArgumentException("cursor must not be negative");
      }
      return value;
    } catch (NumberFormatException exception) {
      throw new IllegalArgumentException("cursor must be a non-negative integer", exception);
    }
  }

  @FunctionalInterface
  interface VersionReader {
    String read();
  }

  private record RejectedOperation(
      String workflowId, LedgerSubmission submission, LedgerOperationStatus status) {}

  private record RejectionReference(com.smartgiclaims.domain.PolicyId policyId, String commandId) {}
}
