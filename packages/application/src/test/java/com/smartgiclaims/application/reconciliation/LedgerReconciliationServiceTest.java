package com.smartgiclaims.application.reconciliation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.smartgiclaims.application.port.ledger.ClaimsLedger;
import com.smartgiclaims.application.port.ledger.GovernedPolicyState;
import com.smartgiclaims.application.port.ledger.IssuePolicyCommand;
import com.smartgiclaims.application.port.ledger.LedgerBackend;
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
import com.smartgiclaims.application.port.persistence.AuditEvent;
import com.smartgiclaims.application.port.persistence.JournalEntry;
import com.smartgiclaims.application.port.persistence.LedgerCheckpoint;
import com.smartgiclaims.application.port.persistence.LedgerCheckpointRepository;
import com.smartgiclaims.application.port.persistence.LedgerOperationJournal;
import com.smartgiclaims.application.port.persistence.LedgerOperationType;
import com.smartgiclaims.application.port.persistence.PrepareLedgerOperation;
import com.smartgiclaims.domain.ActorRef;
import com.smartgiclaims.domain.OperationId;
import com.smartgiclaims.domain.PolicyId;
import com.smartgiclaims.domain.ReasonCode;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class LedgerReconciliationServiceTest {
  private static final Instant NOW = Instant.parse("2026-07-26T12:00:00Z");
  private static final LedgerOperationRef KNOWN = new LedgerOperationRef("canton:update:known");
  private static final LedgerOperationRef UNKNOWN = new LedgerOperationRef("canton:update:unknown");
  private static final LedgerPolicyRef POLICY_REF =
      new LedgerPolicyRef("canton:policy:00000000-0000-0000-0000-000000000001");

  @Test
  void finalizesKnownOperationAuditsItAndAdvancesCheckpoint() {
    InMemoryJournal journal = new InMemoryJournal(pendingEntry());
    InMemoryCheckpoints checkpoints = new InMemoryCheckpoints();
    List<AuditEvent> audits = new ArrayList<>();
    LedgerReconciliationService service =
        new LedgerReconciliationService(
            "canton-worker",
            LedgerBackend.CANTON,
            new ReconciliationLedger(),
            checkpoints,
            journal,
            audits::add,
            Runnable::run,
            Clock.fixed(NOW, ZoneOffset.UTC));

    LedgerReconciliationResult result = service.reconcileNextBatch();

    assertEquals(new OperationCursor("0"), result.previousCursor());
    assertEquals(new OperationCursor("42"), result.nextCursor());
    assertEquals(2, result.observedOperations());
    assertEquals(1, result.finalizedOperations());
    assertEquals(1, result.unknownOperations());
    assertEquals(LedgerOperationState.FINALIZED, journal.entry.state());
    assertEquals(1, audits.size());
    assertEquals("oracle", audits.getFirst().actorType());
    assertEquals(new OperationCursor("42"), checkpoints.checkpoint.orElseThrow().cursor());

    LedgerReconciliationResult replay = service.reconcileNextBatch();

    assertEquals(0, replay.observedOperations());
    assertEquals(1, audits.size());
  }

  private static JournalEntry pendingEntry() {
    return new JournalEntry(
        new OperationId(UUID.fromString("00000000-0000-0000-0000-000000000010")),
        new PolicyId(UUID.fromString("00000000-0000-0000-0000-000000000001")),
        LedgerOperationType.SUBMIT_OBSERVATION,
        "observe-1",
        "sha256:request",
        LedgerBackend.CANTON,
        new ActorRef("oracle:weather-simulator"),
        Optional.empty(),
        LedgerOperationState.SUBMITTED,
        Optional.of(KNOWN),
        Optional.empty(),
        Optional.empty(),
        NOW.minusSeconds(60),
        Optional.empty());
  }

  private static LedgerOperationStatus status(LedgerOperationRef operationRef) {
    return new LedgerOperationStatus(
        operationRef,
        LedgerOperationState.FINALIZED,
        Optional.of(POLICY_REF),
        Optional.of(ReasonCode.THRESHOLD_MET),
        Optional.of("update-hash"),
        NOW);
  }

  private static final class InMemoryCheckpoints implements LedgerCheckpointRepository {
    private Optional<LedgerCheckpoint> checkpoint = Optional.empty();

    @Override
    public Optional<LedgerCheckpoint> find(String consumerName, LedgerBackend backend) {
      return checkpoint;
    }

    @Override
    public void save(LedgerCheckpoint value) {
      checkpoint = Optional.of(value);
    }
  }

  private static final class InMemoryJournal implements LedgerOperationJournal {
    private JournalEntry entry;

    private InMemoryJournal(JournalEntry entry) {
      this.entry = entry;
    }

    @Override
    public JournalEntry prepare(PrepareLedgerOperation operation) {
      throw new UnsupportedOperationException();
    }

    @Override
    public JournalEntry markSubmitted(OperationId operationId, LedgerSubmission submission) {
      throw new UnsupportedOperationException();
    }

    @Override
    public JournalEntry markTerminal(OperationId operationId, LedgerOperationStatus status) {
      entry =
          new JournalEntry(
              entry.operationId(),
              entry.policyId(),
              entry.operationType(),
              entry.idempotencyKey(),
              entry.requestHash(),
              entry.backend(),
              entry.actor(),
              entry.payoutId(),
              status.state(),
              Optional.of(status.operationRef()),
              status.reasonCode(),
              status.resultHash(),
              entry.createdAt(),
              Optional.of(status.updatedAt()));
      return entry;
    }

    @Override
    public Optional<JournalEntry> findByLedgerOperationRef(LedgerOperationRef operationRef) {
      return entry.ledgerOperationRef().filter(operationRef::equals).map(ignored -> entry);
    }
  }

  private static final class ReconciliationLedger implements ClaimsLedger {
    @Override
    public ReconciliationBatch reconcileKnownOperations(OperationCursor cursor) {
      if (cursor.equals(new OperationCursor("42"))) {
        return new ReconciliationBatch(cursor, List.of(), false);
      }
      return new ReconciliationBatch(
          new OperationCursor("42"), List.of(status(KNOWN), status(UNKNOWN)), false);
    }

    @Override
    public LedgerCapabilities capabilities() {
      throw new UnsupportedOperationException();
    }

    @Override
    public LedgerHealth healthCheck() {
      throw new UnsupportedOperationException();
    }

    @Override
    public LedgerSubmission issuePolicy(IssuePolicyCommand command) {
      throw new UnsupportedOperationException();
    }

    @Override
    public LedgerSubmission submitObservation(ObservationCommand command) {
      throw new UnsupportedOperationException();
    }

    @Override
    public LedgerSubmission requestReview(ReviewRequestCommand command) {
      throw new UnsupportedOperationException();
    }

    @Override
    public LedgerSubmission submitReviewDecision(ReviewDecisionCommand command) {
      throw new UnsupportedOperationException();
    }

    @Override
    public LedgerSubmission recordSettlement(SettlementCommand command) {
      throw new UnsupportedOperationException();
    }

    @Override
    public GovernedPolicyState getPolicyState(LedgerPolicyRef policyRef) {
      throw new UnsupportedOperationException();
    }

    @Override
    public LedgerOperationStatus getOperation(LedgerOperationRef operationRef) {
      throw new UnsupportedOperationException();
    }
  }
}
