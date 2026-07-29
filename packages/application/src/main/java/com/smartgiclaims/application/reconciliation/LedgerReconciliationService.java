package com.smartgiclaims.application.reconciliation;

import com.smartgiclaims.application.audit.TerminalAuditEvent;
import com.smartgiclaims.application.port.TransactionRunner;
import com.smartgiclaims.application.port.ledger.ClaimsLedger;
import com.smartgiclaims.application.port.ledger.LedgerBackend;
import com.smartgiclaims.application.port.ledger.LedgerOperationState;
import com.smartgiclaims.application.port.ledger.LedgerOperationStatus;
import com.smartgiclaims.application.port.ledger.OperationCursor;
import com.smartgiclaims.application.port.ledger.ReconciliationBatch;
import com.smartgiclaims.application.port.persistence.AuditEventRepository;
import com.smartgiclaims.application.port.persistence.JournalEntry;
import com.smartgiclaims.application.port.persistence.LedgerCheckpoint;
import com.smartgiclaims.application.port.persistence.LedgerCheckpointRepository;
import com.smartgiclaims.application.port.persistence.LedgerOperationJournal;
import java.time.Clock;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

public final class LedgerReconciliationService {
  private final String consumerName;
  private final LedgerBackend backend;
  private final ClaimsLedger ledger;
  private final LedgerCheckpointRepository checkpoints;
  private final LedgerOperationJournal journal;
  private final AuditEventRepository audits;
  private final TransactionRunner transactions;
  private final Clock clock;

  public LedgerReconciliationService(
      String consumerName,
      LedgerBackend backend,
      ClaimsLedger ledger,
      LedgerCheckpointRepository checkpoints,
      LedgerOperationJournal journal,
      AuditEventRepository audits,
      TransactionRunner transactions,
      Clock clock) {
    this.consumerName = requireText(consumerName, "consumerName");
    this.backend = Objects.requireNonNull(backend, "backend must not be null");
    this.ledger = Objects.requireNonNull(ledger, "ledger must not be null");
    this.checkpoints = Objects.requireNonNull(checkpoints, "checkpoints must not be null");
    this.journal = Objects.requireNonNull(journal, "journal must not be null");
    this.audits = Objects.requireNonNull(audits, "audits must not be null");
    this.transactions = Objects.requireNonNull(transactions, "transactions must not be null");
    this.clock = Objects.requireNonNull(clock, "clock must not be null");
  }

  public LedgerReconciliationResult reconcileNextBatch() {
    OperationCursor previousCursor =
        checkpoints
            .find(consumerName, backend)
            .map(LedgerCheckpoint::cursor)
            .orElseGet(() -> new OperationCursor("0"));
    ReconciliationBatch batch = ledger.reconcileKnownOperations(previousCursor);
    AtomicInteger finalized = new AtomicInteger();
    AtomicInteger unknown = new AtomicInteger();

    transactions.run(
        () -> {
          for (LedgerOperationStatus status : batch.operations()) {
            Optional<JournalEntry> known = journal.findByLedgerOperationRef(status.operationRef());
            if (known.isEmpty()) {
              unknown.incrementAndGet();
              continue;
            }
            JournalEntry entry = known.orElseThrow();
            if (entry.backend() != backend) {
              throw new IllegalStateException(
                  "ledger operation backend does not match reconciliation backend");
            }
            if (isTerminal(entry.state())) {
              continue;
            }
            if (!isTerminal(status.state())) {
              continue;
            }
            JournalEntry terminal = journal.markTerminal(entry.operationId(), status);
            audits.append(TerminalAuditEvent.from(terminal, entry.actor(), entry.payoutId()));
            finalized.incrementAndGet();
          }
          checkpoints.save(
              new LedgerCheckpoint(consumerName, backend, batch.nextCursor(), clock.instant()));
        });

    return new LedgerReconciliationResult(
        previousCursor,
        batch.nextCursor(),
        batch.operations().size(),
        finalized.get(),
        unknown.get(),
        batch.hasMore());
  }

  private static boolean isTerminal(LedgerOperationState state) {
    return state == LedgerOperationState.FINALIZED || state == LedgerOperationState.REJECTED;
  }

  private static String requireText(String value, String name) {
    Objects.requireNonNull(value, name + " must not be null");
    if (value.isBlank()) {
      throw new IllegalArgumentException(name + " must not be blank");
    }
    return value;
  }
}
