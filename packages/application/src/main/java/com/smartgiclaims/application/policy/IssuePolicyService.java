package com.smartgiclaims.application.policy;

import com.smartgiclaims.application.audit.TerminalAuditEvent;
import com.smartgiclaims.application.port.IdGenerator;
import com.smartgiclaims.application.port.TransactionRunner;
import com.smartgiclaims.application.port.ledger.ClaimsLedger;
import com.smartgiclaims.application.port.ledger.IssuePolicyCommand;
import com.smartgiclaims.application.port.ledger.LedgerBackend;
import com.smartgiclaims.application.port.ledger.LedgerOperationRef;
import com.smartgiclaims.application.port.ledger.LedgerOperationState;
import com.smartgiclaims.application.port.ledger.LedgerOperationStatus;
import com.smartgiclaims.application.port.ledger.LedgerPolicyRef;
import com.smartgiclaims.application.port.ledger.LedgerSubmission;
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

public final class IssuePolicyService {
  private final ClaimsLedger ledger;
  private final LedgerBackend backend;
  private final String network;
  private final String contractSchemaVersion;
  private final AuditEventRepository audits;
  private final LedgerOperationJournal journal;
  private final PolicyLedgerBindingRepository bindings;
  private final TransactionRunner transactions;
  private final IdGenerator ids;
  private final Clock clock;

  public IssuePolicyService(
      ClaimsLedger ledger,
      LedgerBackend backend,
      String network,
      String contractSchemaVersion,
      AuditEventRepository audits,
      LedgerOperationJournal journal,
      PolicyLedgerBindingRepository bindings,
      TransactionRunner transactions,
      IdGenerator ids,
      Clock clock) {
    this.ledger = Objects.requireNonNull(ledger, "ledger must not be null");
    this.backend = Objects.requireNonNull(backend, "backend must not be null");
    this.network = requireText(network, "network");
    this.contractSchemaVersion = requireText(contractSchemaVersion, "contractSchemaVersion");
    this.audits = Objects.requireNonNull(audits, "audits must not be null");
    this.journal = Objects.requireNonNull(journal, "journal must not be null");
    this.bindings = Objects.requireNonNull(bindings, "bindings must not be null");
    this.transactions = Objects.requireNonNull(transactions, "transactions must not be null");
    this.ids = Objects.requireNonNull(ids, "ids must not be null");
    this.clock = Objects.requireNonNull(clock, "clock must not be null");
  }

  public IssuePolicyResult issue(IssuePolicyCommand command) {
    Objects.requireNonNull(command, "command must not be null");
    JournalEntry journalEntry =
        journal.prepare(
            new PrepareLedgerOperation(
                new OperationId(ids.nextUuid()),
                command.policyId(),
                LedgerOperationType.ISSUE_POLICY,
                command.idempotencyKey(),
                IssuePolicyCommandFingerprint.sha256(command),
                backend,
                command.issuer(),
                Optional.empty(),
                clock.instant()));

    if (journalEntry.state() == LedgerOperationState.FINALIZED) {
      transactions.run(
          () ->
              audits.append(
                  TerminalAuditEvent.from(journalEntry, command.issuer(), Optional.empty())));
      PolicyLedgerBinding binding =
          bindings
              .findByPolicyId(command.policyId())
              .orElseThrow(() -> new IllegalStateException("finalized policy binding is missing"));
      return result(journalEntry, binding.policyRef());
    }

    LedgerOperationRef operationRef =
        journalEntry
            .ledgerOperationRef()
            .orElseGet(() -> submit(command, journalEntry.operationId()).operationRef());
    LedgerOperationStatus status = ledger.getOperation(operationRef);

    if (status.state() == LedgerOperationState.FINALIZED) {
      LedgerPolicyRef policyRef =
          status
              .policyRef()
              .orElseThrow(
                  () -> new IllegalStateException("finalized issuance has no policy reference"));
      transactions.run(
          () -> {
            bindings.saveImmutable(
                new PolicyLedgerBinding(
                    command.policyId(),
                    command.policyholder(),
                    backend,
                    network,
                    policyRef,
                    contractSchemaVersion,
                    clock.instant()));
            JournalEntry terminalEntry = journal.markTerminal(journalEntry.operationId(), status);
            audits.append(
                TerminalAuditEvent.from(terminalEntry, command.issuer(), Optional.empty()));
          });
      return new IssuePolicyResult(
          journalEntry.operationId(),
          command.policyId(),
          operationRef,
          status.state(),
          status.policyRef(),
          status.reasonCode());
    }

    if (status.state() == LedgerOperationState.REJECTED) {
      transactions.run(
          () -> {
            JournalEntry terminalEntry = journal.markTerminal(journalEntry.operationId(), status);
            audits.append(
                TerminalAuditEvent.from(terminalEntry, command.issuer(), Optional.empty()));
          });
    }
    return new IssuePolicyResult(
        journalEntry.operationId(),
        command.policyId(),
        operationRef,
        status.state(),
        status.policyRef(),
        status.reasonCode());
  }

  private LedgerSubmission submit(IssuePolicyCommand command, OperationId operationId) {
    LedgerSubmission submission = ledger.issuePolicy(command);
    if (!isTerminal(submission.state())) {
      journal.markSubmitted(operationId, submission);
    }
    return submission;
  }

  private static boolean isTerminal(LedgerOperationState state) {
    return state == LedgerOperationState.FINALIZED || state == LedgerOperationState.REJECTED;
  }

  private IssuePolicyResult result(JournalEntry entry, LedgerPolicyRef policyRef) {
    LedgerOperationRef operationRef =
        entry
            .ledgerOperationRef()
            .orElseThrow(
                () -> new IllegalStateException("terminal operation reference is missing"));
    return new IssuePolicyResult(
        entry.operationId(),
        entry.policyId(),
        operationRef,
        entry.state(),
        java.util.Optional.of(policyRef),
        entry.resultCode());
  }

  private static String requireText(String value, String name) {
    Objects.requireNonNull(value, name + " must not be null");
    if (value.isBlank()) {
      throw new IllegalArgumentException(name + " must not be blank");
    }
    return value;
  }
}
