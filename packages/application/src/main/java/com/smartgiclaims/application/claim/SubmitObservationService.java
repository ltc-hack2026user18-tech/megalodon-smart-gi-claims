package com.smartgiclaims.application.claim;

import com.smartgiclaims.application.audit.TerminalAuditEvent;
import com.smartgiclaims.application.automation.PolicyAutomationService;
import com.smartgiclaims.application.port.IdGenerator;
import com.smartgiclaims.application.port.TransactionRunner;
import com.smartgiclaims.application.port.ledger.ClaimsLedger;
import com.smartgiclaims.application.port.ledger.ClaimsLedgerRouter;
import com.smartgiclaims.application.port.ledger.LedgerOperationRef;
import com.smartgiclaims.application.port.ledger.LedgerOperationState;
import com.smartgiclaims.application.port.ledger.LedgerOperationStatus;
import com.smartgiclaims.application.port.ledger.LedgerSubmission;
import com.smartgiclaims.application.port.ledger.ObservationCommand;
import com.smartgiclaims.application.port.persistence.AuditEventRepository;
import com.smartgiclaims.application.port.persistence.JournalEntry;
import com.smartgiclaims.application.port.persistence.LedgerOperationJournal;
import com.smartgiclaims.application.port.persistence.LedgerOperationType;
import com.smartgiclaims.application.port.persistence.PolicyLedgerBinding;
import com.smartgiclaims.application.port.persistence.PolicyLedgerBindingRepository;
import com.smartgiclaims.application.port.persistence.PrepareLedgerOperation;
import com.smartgiclaims.domain.OperationId;
import java.time.Clock;
import java.util.Objects;
import java.util.Optional;

public final class SubmitObservationService {
  private final ClaimsLedgerRouter ledgers;
  private final AuditEventRepository audits;
  private final LedgerOperationJournal journal;
  private final PolicyLedgerBindingRepository bindings;
  private final TransactionRunner transactions;
  private final PolicyAutomationService automation;
  private final IdGenerator ids;
  private final Clock clock;

  public SubmitObservationService(
      ClaimsLedgerRouter ledgers,
      AuditEventRepository audits,
      LedgerOperationJournal journal,
      PolicyLedgerBindingRepository bindings,
      PolicyAutomationService automation,
      TransactionRunner transactions,
      IdGenerator ids,
      Clock clock) {
    this.ledgers = Objects.requireNonNull(ledgers, "ledgers must not be null");
    this.audits = Objects.requireNonNull(audits, "audits must not be null");
    this.journal = Objects.requireNonNull(journal, "journal must not be null");
    this.bindings = Objects.requireNonNull(bindings, "bindings must not be null");
    this.automation = Objects.requireNonNull(automation, "automation must not be null");
    this.transactions = Objects.requireNonNull(transactions, "transactions must not be null");
    this.ids = Objects.requireNonNull(ids, "ids must not be null");
    this.clock = Objects.requireNonNull(clock, "clock must not be null");
  }

  public SubmitObservationResult submit(ObservationCommand command) {
    Objects.requireNonNull(command, "command must not be null");
    PolicyLedgerBinding binding =
        bindings
            .findByPolicyId(command.policyId())
            .orElseThrow(() -> new java.util.NoSuchElementException("policy was not found"));
    ClaimsLedger ledger = ledgers.forBackend(binding.backend());
    if (automation.isPaused(command.policyId())) {
      throw new IllegalStateException("automatic claim evaluation is paused");
    }
    JournalEntry entry =
        journal.prepare(
            new PrepareLedgerOperation(
                new OperationId(ids.nextUuid()),
                command.policyId(),
                LedgerOperationType.SUBMIT_OBSERVATION,
                command.idempotencyKey(),
                ObservationCommandFingerprint.sha256(command),
                binding.backend(),
                command.oracle(),
                Optional.empty(),
                clock.instant()));

    if (isTerminal(entry.state())) {
      transactions.run(
          () -> audits.append(TerminalAuditEvent.from(entry, command.oracle(), Optional.empty())));
      return result(entry);
    }

    LedgerOperationRef operationRef =
        entry
            .ledgerOperationRef()
            .orElseGet(() -> submit(ledger, command, entry.operationId()).operationRef());
    LedgerOperationStatus status = ledger.getOperation(operationRef);
    if (isTerminal(status.state())) {
      transactions.run(
          () -> {
            JournalEntry terminalEntry = journal.markTerminal(entry.operationId(), status);
            audits.append(
                TerminalAuditEvent.from(terminalEntry, command.oracle(), Optional.empty()));
          });
    }
    return new SubmitObservationResult(
        entry.operationId(), command.policyId(), operationRef, status.state(), status.reasonCode());
  }

  private LedgerSubmission submit(
      ClaimsLedger ledger, ObservationCommand command, OperationId operationId) {
    LedgerSubmission submission = ledger.submitObservation(command);
    if (!isTerminal(submission.state())) {
      journal.markSubmitted(operationId, submission);
    }
    return submission;
  }

  private SubmitObservationResult result(JournalEntry entry) {
    return new SubmitObservationResult(
        entry.operationId(),
        entry.policyId(),
        entry
            .ledgerOperationRef()
            .orElseThrow(
                () -> new IllegalStateException("terminal operation reference is missing")),
        entry.state(),
        entry.resultCode());
  }

  private static boolean isTerminal(LedgerOperationState state) {
    return state == LedgerOperationState.FINALIZED || state == LedgerOperationState.REJECTED;
  }
}
