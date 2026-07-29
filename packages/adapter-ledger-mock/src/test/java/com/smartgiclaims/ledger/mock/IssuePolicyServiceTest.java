package com.smartgiclaims.ledger.mock;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.smartgiclaims.application.policy.IssuePolicyResult;
import com.smartgiclaims.application.policy.IssuePolicyService;
import com.smartgiclaims.application.port.ledger.IssuePolicyCommand;
import com.smartgiclaims.application.port.ledger.LedgerBackend;
import com.smartgiclaims.application.port.ledger.LedgerOperationState;
import com.smartgiclaims.application.port.ledger.LedgerOperationStatus;
import com.smartgiclaims.application.port.ledger.LedgerSubmission;
import com.smartgiclaims.application.port.persistence.AuditEvent;
import com.smartgiclaims.application.port.persistence.JournalEntry;
import com.smartgiclaims.application.port.persistence.LedgerOperationJournal;
import com.smartgiclaims.application.port.persistence.PolicyLedgerBinding;
import com.smartgiclaims.application.port.persistence.PolicyLedgerBindingRepository;
import com.smartgiclaims.application.port.persistence.PrepareLedgerOperation;
import com.smartgiclaims.domain.ActorRef;
import com.smartgiclaims.domain.CoverWindow;
import com.smartgiclaims.domain.Money;
import com.smartgiclaims.domain.OperationId;
import com.smartgiclaims.domain.PolicyId;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class IssuePolicyServiceTest {
  private static final Instant NOW = Instant.parse("2026-07-26T00:00:00Z");
  private static final UUID OPERATION_ID = UUID.fromString("0190f1d0-8e30-7000-8000-000000000099");

  @Test
  void preparesSubmitsFinalizesAndBindsExactlyOnceAcrossReplay() {
    InMemoryJournal journal = new InMemoryJournal();
    InMemoryBindings bindings = new InMemoryBindings();
    Map<UUID, AuditEvent> audits = new HashMap<>();
    IssuePolicyService service =
        new IssuePolicyService(
            new MockClaimsLedger(Clock.fixed(NOW, ZoneOffset.UTC)),
            LedgerBackend.MOCK,
            "local",
            "1",
            event -> audits.putIfAbsent(event.eventId(), event),
            journal,
            bindings,
            Runnable::run,
            () -> OPERATION_ID,
            Clock.fixed(NOW, ZoneOffset.UTC));
    IssuePolicyCommand command = command();

    IssuePolicyResult first = service.issue(command);
    IssuePolicyResult replay = service.issue(command);

    assertEquals(LedgerOperationState.FINALIZED, first.state());
    assertEquals(first, replay);
    assertEquals(1, journal.entries.size());
    assertEquals(1, bindings.values.size());
    assertEquals(1, audits.size());
    assertEquals(
        "mock:policy:" + command.policyId(), first.ledgerPolicyRef().orElseThrow().value());
  }

  private static IssuePolicyCommand command() {
    return new IssuePolicyCommand(
        new PolicyId(UUID.fromString("0190f1d0-8e30-7000-8000-000000000001")),
        new ActorRef("insurer:weather-income-shield"),
        new ActorRef("customer:synthetic-001"),
        "weather-income-shield@1",
        new CoverWindow(
            Instant.parse("2026-07-26T00:00:00Z"), Instant.parse("2026-08-02T00:00:00Z")),
        "location:blr-zone-1",
        50,
        Money.inr(100_000),
        "metadata:one",
        "issue-policy-1");
  }

  private static final class InMemoryJournal implements LedgerOperationJournal {
    private final Map<String, JournalEntry> entries = new HashMap<>();

    @Override
    public JournalEntry prepare(PrepareLedgerOperation operation) {
      JournalEntry existing = entries.get(operation.idempotencyKey());
      if (existing != null) {
        if (!existing.requestHash().equals(operation.requestHash())) {
          throw new IllegalArgumentException("idempotency conflict");
        }
        return existing;
      }
      JournalEntry prepared =
          new JournalEntry(
              operation.operationId(),
              operation.policyId(),
              operation.operationType(),
              operation.idempotencyKey(),
              operation.requestHash(),
              operation.backend(),
              operation.actor(),
              operation.payoutId(),
              LedgerOperationState.PREPARED,
              Optional.empty(),
              Optional.empty(),
              Optional.empty(),
              operation.createdAt(),
              Optional.empty());
      entries.put(operation.idempotencyKey(), prepared);
      return prepared;
    }

    @Override
    public JournalEntry markSubmitted(OperationId operationId, LedgerSubmission submission) {
      JournalEntry current = onlyEntry(operationId);
      JournalEntry submitted =
          new JournalEntry(
              current.operationId(),
              current.policyId(),
              current.operationType(),
              current.idempotencyKey(),
              current.requestHash(),
              current.backend(),
              current.actor(),
              current.payoutId(),
              submission.state(),
              Optional.of(submission.operationRef()),
              Optional.empty(),
              Optional.empty(),
              current.createdAt(),
              Optional.empty());
      entries.put(current.idempotencyKey(), submitted);
      return submitted;
    }

    @Override
    public JournalEntry markTerminal(OperationId operationId, LedgerOperationStatus status) {
      JournalEntry current = onlyEntry(operationId);
      JournalEntry terminal =
          new JournalEntry(
              current.operationId(),
              current.policyId(),
              current.operationType(),
              current.idempotencyKey(),
              current.requestHash(),
              current.backend(),
              current.actor(),
              current.payoutId(),
              status.state(),
              Optional.of(status.operationRef()),
              status.reasonCode(),
              status.resultHash(),
              current.createdAt(),
              Optional.of(status.updatedAt()));
      entries.put(current.idempotencyKey(), terminal);
      return terminal;
    }

    private JournalEntry onlyEntry(OperationId operationId) {
      return entries.values().stream()
          .filter(entry -> entry.operationId().equals(operationId))
          .findFirst()
          .orElseThrow();
    }
  }

  private static final class InMemoryBindings implements PolicyLedgerBindingRepository {
    private final Map<PolicyId, PolicyLedgerBinding> values = new HashMap<>();

    @Override
    public void saveImmutable(PolicyLedgerBinding binding) {
      values.putIfAbsent(binding.policyId(), binding);
    }

    @Override
    public Optional<PolicyLedgerBinding> findByPolicyId(PolicyId policyId) {
      return Optional.ofNullable(values.get(policyId));
    }

    @Override
    public java.util.List<PolicyLedgerBinding> listByPolicyholder(
        ActorRef policyholder,
        Optional<java.time.Instant> boundBefore,
        Optional<PolicyId> policyIdBefore,
        int limit) {
      return values.values().stream()
          .filter(binding -> binding.policyholder().equals(policyholder))
          .sorted(
              java.util.Comparator.comparing(PolicyLedgerBinding::boundAt)
                  .reversed()
                  .thenComparing(
                      binding -> binding.policyId().value(), java.util.Comparator.reverseOrder()))
          .filter(
              binding ->
                  boundBefore.isEmpty()
                      || binding.boundAt().isBefore(boundBefore.get())
                      || (binding.boundAt().equals(boundBefore.get())
                          && policyIdBefore
                              .map(id -> binding.policyId().value().compareTo(id.value()) < 0)
                              .orElse(true)))
          .limit(limit)
          .toList();
    }
  }
}
