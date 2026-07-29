package com.smartgiclaims.application.claim;

import com.smartgiclaims.application.audit.TerminalAuditEvent;
import com.smartgiclaims.application.port.IdGenerator;
import com.smartgiclaims.application.port.TransactionRunner;
import com.smartgiclaims.application.port.ledger.ClaimsLedger;
import com.smartgiclaims.application.port.ledger.ClaimsLedgerRouter;
import com.smartgiclaims.application.port.ledger.LedgerOperationRef;
import com.smartgiclaims.application.port.ledger.LedgerOperationState;
import com.smartgiclaims.application.port.ledger.LedgerOperationStatus;
import com.smartgiclaims.application.port.ledger.LedgerSubmission;
import com.smartgiclaims.application.port.ledger.ReviewDecisionCommand;
import com.smartgiclaims.application.port.persistence.AuditEventRepository;
import com.smartgiclaims.application.port.persistence.JournalEntry;
import com.smartgiclaims.application.port.persistence.LedgerOperationJournal;
import com.smartgiclaims.application.port.persistence.LedgerOperationType;
import com.smartgiclaims.application.port.persistence.PolicyLedgerBinding;
import com.smartgiclaims.application.port.persistence.PolicyLedgerBindingRepository;
import com.smartgiclaims.application.port.persistence.PrepareLedgerOperation;
import com.smartgiclaims.domain.OperationId;
import java.time.Clock;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;

public final class SubmitReviewDecisionService {
  private final ClaimsLedgerRouter ledgers;
  private final AuditEventRepository audits;
  private final LedgerOperationJournal journal;
  private final PolicyLedgerBindingRepository bindings;
  private final TransactionRunner transactions;
  private final IdGenerator ids;
  private final Clock clock;

  public SubmitReviewDecisionService(
      ClaimsLedgerRouter ledgers,
      AuditEventRepository audits,
      LedgerOperationJournal journal,
      PolicyLedgerBindingRepository bindings,
      TransactionRunner transactions,
      IdGenerator ids,
      Clock clock) {
    this.ledgers = Objects.requireNonNull(ledgers, "ledgers must not be null");
    this.audits = Objects.requireNonNull(audits, "audits must not be null");
    this.journal = Objects.requireNonNull(journal, "journal must not be null");
    this.bindings = Objects.requireNonNull(bindings, "bindings must not be null");
    this.transactions = Objects.requireNonNull(transactions, "transactions must not be null");
    this.ids = Objects.requireNonNull(ids, "ids must not be null");
    this.clock = Objects.requireNonNull(clock, "clock must not be null");
  }

  public ReviewDecisionResult submit(SubmitReviewDecisionInput input) {
    Objects.requireNonNull(input, "input must not be null");
    PolicyLedgerBinding binding =
        bindings
            .findByPolicyId(input.policyId())
            .orElseThrow(() -> new NoSuchElementException("policy was not found"));
    ClaimsLedger ledger = ledgers.forBackend(binding.backend());
    JournalEntry entry =
        journal.prepare(
            new PrepareLedgerOperation(
                new OperationId(ids.nextUuid()),
                input.policyId(),
                LedgerOperationType.SUBMIT_REVIEW_DECISION,
                input.idempotencyKey(),
                ReviewDecisionCommandFingerprint.sha256(
                    input.policyId(),
                    input.reviewId(),
                    input.reviewer(),
                    input.approved(),
                    input.reasonHash()),
                binding.backend(),
                input.reviewer(),
                Optional.empty(),
                clock.instant()));

    if (isTerminal(entry.state())) {
      transactions.run(
          () -> audits.append(TerminalAuditEvent.from(entry, input.reviewer(), Optional.empty())));
      return result(entry, input.reviewId());
    }

    ReviewDecisionCommand command =
        new ReviewDecisionCommand(
            input.policyId(),
            input.reviewId(),
            input.reviewer(),
            input.approved(),
            input.reasonHash(),
            input.idempotencyKey(),
            entry.createdAt());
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
                TerminalAuditEvent.from(terminalEntry, input.reviewer(), Optional.empty()));
          });
    }
    return new ReviewDecisionResult(
        entry.operationId(),
        input.policyId(),
        input.reviewId(),
        operationRef,
        status.state(),
        status.reasonCode());
  }

  private LedgerSubmission submit(
      ClaimsLedger ledger, ReviewDecisionCommand command, OperationId operationId) {
    LedgerSubmission submission = ledger.submitReviewDecision(command);
    if (!isTerminal(submission.state())) {
      journal.markSubmitted(operationId, submission);
    }
    return submission;
  }

  private static ReviewDecisionResult result(
      JournalEntry entry, com.smartgiclaims.domain.ReviewId reviewId) {
    return new ReviewDecisionResult(
        entry.operationId(),
        entry.policyId(),
        reviewId,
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
