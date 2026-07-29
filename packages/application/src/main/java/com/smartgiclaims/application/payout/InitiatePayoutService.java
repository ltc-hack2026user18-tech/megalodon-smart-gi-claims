package com.smartgiclaims.application.payout;

import com.smartgiclaims.application.IdempotencyConflictException;
import com.smartgiclaims.application.audit.TerminalAuditEvent;
import com.smartgiclaims.application.port.IdGenerator;
import com.smartgiclaims.application.port.TransactionRunner;
import com.smartgiclaims.application.port.ledger.ClaimsLedger;
import com.smartgiclaims.application.port.ledger.ClaimsLedgerRouter;
import com.smartgiclaims.application.port.ledger.GovernedPolicyState;
import com.smartgiclaims.application.port.ledger.LedgerOperationRef;
import com.smartgiclaims.application.port.ledger.LedgerOperationState;
import com.smartgiclaims.application.port.ledger.LedgerOperationStatus;
import com.smartgiclaims.application.port.ledger.LedgerSubmission;
import com.smartgiclaims.application.port.ledger.SettlementCommand;
import com.smartgiclaims.application.port.payout.PayoutInstruction;
import com.smartgiclaims.application.port.payout.PayoutProvider;
import com.smartgiclaims.application.port.payout.PayoutProviderResult;
import com.smartgiclaims.application.port.payout.PayoutProviderStatus;
import com.smartgiclaims.application.port.persistence.AuditEventRepository;
import com.smartgiclaims.application.port.persistence.JournalEntry;
import com.smartgiclaims.application.port.persistence.LedgerOperationJournal;
import com.smartgiclaims.application.port.persistence.LedgerOperationType;
import com.smartgiclaims.application.port.persistence.PayoutAttempt;
import com.smartgiclaims.application.port.persistence.PayoutAttemptRepository;
import com.smartgiclaims.application.port.persistence.PayoutAttemptState;
import com.smartgiclaims.application.port.persistence.PolicyLedgerBinding;
import com.smartgiclaims.application.port.persistence.PolicyLedgerBindingRepository;
import com.smartgiclaims.application.port.persistence.PrepareLedgerOperation;
import com.smartgiclaims.application.port.persistence.PreparePayoutAttempt;
import com.smartgiclaims.domain.ClaimStatus;
import com.smartgiclaims.domain.OperationId;
import com.smartgiclaims.domain.PayoutId;
import com.smartgiclaims.domain.PayoutStatus;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.HexFormat;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;

public final class InitiatePayoutService {
  private final ClaimsLedgerRouter ledgers;
  private final PayoutProvider provider;
  private final PayoutAttemptRepository attempts;
  private final AuditEventRepository audits;
  private final LedgerOperationJournal journal;
  private final PolicyLedgerBindingRepository bindings;
  private final TransactionRunner transactions;
  private final IdGenerator ids;
  private final Clock clock;

  public InitiatePayoutService(
      ClaimsLedgerRouter ledgers,
      PayoutProvider provider,
      PayoutAttemptRepository attempts,
      AuditEventRepository audits,
      LedgerOperationJournal journal,
      PolicyLedgerBindingRepository bindings,
      TransactionRunner transactions,
      IdGenerator ids,
      Clock clock) {
    this.ledgers = Objects.requireNonNull(ledgers, "ledgers must not be null");
    this.provider = Objects.requireNonNull(provider, "provider must not be null");
    this.attempts = Objects.requireNonNull(attempts, "attempts must not be null");
    this.audits = Objects.requireNonNull(audits, "audits must not be null");
    this.journal = Objects.requireNonNull(journal, "journal must not be null");
    this.bindings = Objects.requireNonNull(bindings, "bindings must not be null");
    this.transactions = Objects.requireNonNull(transactions, "transactions must not be null");
    this.ids = Objects.requireNonNull(ids, "ids must not be null");
    this.clock = Objects.requireNonNull(clock, "clock must not be null");
  }

  public InitiatePayoutResult initiate(InitiatePayoutInput input) {
    Objects.requireNonNull(input, "input must not be null");
    PolicyLedgerBinding binding =
        bindings
            .findByPolicyId(input.policyId())
            .orElseThrow(() -> new NoSuchElementException("policy was not found"));
    ClaimsLedger ledger = ledgers.forBackend(binding.backend());
    GovernedPolicyState policy = ledger.getPolicyState(binding.policyRef());
    String requestHash = PayoutRequestFingerprint.sha256(input.policyId(), policy.payoutAmount());
    Optional<PayoutAttempt> replay = attempts.findByIdempotencyKey(input.idempotencyKey());
    PayoutAttempt attempt;
    if (replay.isPresent()) {
      attempt = replay.orElseThrow();
      if (!attempt.policyId().equals(input.policyId())
          || !attempt.requestHash().equals(requestHash)
          || !attempt.amount().equals(policy.payoutAmount())) {
        throw new IdempotencyConflictException(input.idempotencyKey());
      }
    } else {
      validateEligible(policy);
      attempt =
          attempts.prepare(
              new PreparePayoutAttempt(
                  new PayoutId(ids.nextUuid()),
                  input.policyId(),
                  input.idempotencyKey(),
                  requestHash,
                  policy.payoutAmount(),
                  clock.instant()));
    }
    if (attempt.state() == PayoutAttemptState.PREPARED) {
      PayoutProviderResult providerResult =
          provider.initiate(
              new PayoutInstruction(
                  attempt.payoutId(), input.policyId(), attempt.amount(), input.idempotencyKey()));
      attempt = attempts.recordProviderResult(attempt.payoutId(), providerResult);
    }
    if (attempt.state() == PayoutAttemptState.UNKNOWN) {
      return new InitiatePayoutResult(
          attempt.payoutId(),
          input.policyId(),
          PayoutProviderStatus.UNKNOWN,
          Optional.empty(),
          Optional.empty());
    }

    SettlementCommand command =
        new SettlementCommand(
            input.policyId(),
            attempt.payoutId(),
            input.operator(),
            attempt.state() == PayoutAttemptState.SUCCEEDED,
            sha256(attempt.providerReference().orElseThrow()),
            "settlement:" + attempt.payoutId(),
            attempt.completedAt().orElseThrow());
    JournalEntry entry =
        journal.prepare(
            new PrepareLedgerOperation(
                new OperationId(ids.nextUuid()),
                input.policyId(),
                LedgerOperationType.RECORD_SETTLEMENT,
                command.idempotencyKey(),
                SettlementCommandFingerprint.sha256(command),
                binding.backend(),
                input.operator(),
                Optional.of(attempt.payoutId()),
                clock.instant()));
    LedgerOperationRef operationRef =
        entry
            .ledgerOperationRef()
            .orElseGet(() -> submit(ledger, command, entry.operationId()).operationRef());
    LedgerOperationStatus status = ledger.getOperation(operationRef);
    if (isTerminal(status.state())) {
      PayoutAttempt terminalAttempt = attempt;
      transactions.run(
          () -> {
            JournalEntry terminalEntry =
                isTerminal(entry.state())
                    ? entry
                    : journal.markTerminal(entry.operationId(), status);
            audits.append(
                TerminalAuditEvent.from(
                    terminalEntry, input.operator(), Optional.of(terminalAttempt.payoutId())));
          });
    }
    return new InitiatePayoutResult(
        attempt.payoutId(),
        input.policyId(),
        providerStatus(attempt.state()),
        Optional.of(status.state()),
        status.reasonCode());
  }

  private LedgerSubmission submit(
      ClaimsLedger ledger, SettlementCommand command, OperationId operationId) {
    LedgerSubmission submission = ledger.recordSettlement(command);
    if (!isTerminal(submission.state())) {
      journal.markSubmitted(operationId, submission);
    }
    return submission;
  }

  private static void validateEligible(GovernedPolicyState policy) {
    boolean authorized =
        policy.claimStatus().equals(Optional.of(ClaimStatus.CLAIM_AUTHORIZED))
            || policy.claimStatus().equals(Optional.of(ClaimStatus.REVIEW_APPROVED));
    if (!authorized || policy.payoutStatus().equals(Optional.of(PayoutStatus.CLAIM_SETTLED))) {
      throw new IllegalStateException("claim is not eligible for payout");
    }
  }

  private static boolean isTerminal(LedgerOperationState state) {
    return state == LedgerOperationState.FINALIZED || state == LedgerOperationState.REJECTED;
  }

  private static PayoutProviderStatus providerStatus(PayoutAttemptState state) {
    return switch (state) {
      case SUCCEEDED -> PayoutProviderStatus.SUCCEEDED;
      case FAILED -> PayoutProviderStatus.FAILED;
      case UNKNOWN -> PayoutProviderStatus.UNKNOWN;
      case PREPARED -> throw new IllegalStateException("provider attempt is still prepared");
    };
  }

  private static String sha256(String value) {
    try {
      return "sha256:"
          + HexFormat.of()
              .formatHex(
                  MessageDigest.getInstance("SHA-256")
                      .digest(value.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException exception) {
      throw new IllegalStateException("SHA-256 is not available", exception);
    }
  }
}
