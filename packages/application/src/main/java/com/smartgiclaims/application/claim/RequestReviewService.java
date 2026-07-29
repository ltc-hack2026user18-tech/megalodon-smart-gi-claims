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
import com.smartgiclaims.application.port.ledger.ReviewRequestCommand;
import com.smartgiclaims.application.port.persistence.AuditEventRepository;
import com.smartgiclaims.application.port.persistence.JournalEntry;
import com.smartgiclaims.application.port.persistence.LedgerOperationJournal;
import com.smartgiclaims.application.port.persistence.LedgerOperationType;
import com.smartgiclaims.application.port.persistence.PolicyLedgerBinding;
import com.smartgiclaims.application.port.persistence.PolicyLedgerBindingRepository;
import com.smartgiclaims.application.port.persistence.PrepareLedgerOperation;
import com.smartgiclaims.domain.OperationId;
import com.smartgiclaims.domain.ReviewId;
import java.time.Clock;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;

public final class RequestReviewService {
  private final ClaimsLedgerRouter ledgers;
  private final AuditEventRepository audits;
  private final LedgerOperationJournal journal;
  private final PolicyLedgerBindingRepository bindings;
  private final TransactionRunner transactions;
  private final IdGenerator ids;
  private final Clock clock;

  public RequestReviewService(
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

  public ReviewRequestResult request(RequestReviewInput input) {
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
                LedgerOperationType.REQUEST_REVIEW,
                input.idempotencyKey(),
                ReviewRequestCommandFingerprint.sha256(
                    input.policyId(), input.policyholder(), input.reasonHash()),
                binding.backend(),
                input.policyholder(),
                Optional.empty(),
                clock.instant()));
    ReviewId reviewId = new ReviewId(entry.operationId().value());

    if (isTerminal(entry.state())) {
      transactions.run(
          () ->
              audits.append(
                  TerminalAuditEvent.from(entry, input.policyholder(), Optional.empty())));
      return result(entry, reviewId);
    }

    ReviewRequestCommand command =
        new ReviewRequestCommand(
            input.policyId(),
            reviewId,
            input.policyholder(),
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
                TerminalAuditEvent.from(terminalEntry, input.policyholder(), Optional.empty()));
          });
    }
    return new ReviewRequestResult(
        entry.operationId(),
        input.policyId(),
        reviewId,
        operationRef,
        status.state(),
        status.reasonCode());
  }

  private LedgerSubmission submit(
      ClaimsLedger ledger, ReviewRequestCommand command, OperationId operationId) {
    LedgerSubmission submission = ledger.requestReview(command);
    if (!isTerminal(submission.state())) {
      journal.markSubmitted(operationId, submission);
    }
    return submission;
  }

  private static ReviewRequestResult result(JournalEntry entry, ReviewId reviewId) {
    return new ReviewRequestResult(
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
