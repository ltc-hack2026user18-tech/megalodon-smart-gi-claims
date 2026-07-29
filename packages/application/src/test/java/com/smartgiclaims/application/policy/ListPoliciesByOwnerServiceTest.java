package com.smartgiclaims.application.policy;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.smartgiclaims.application.port.ledger.ClaimsLedger;
import com.smartgiclaims.application.port.ledger.GovernedPolicyState;
import com.smartgiclaims.application.port.ledger.IssuePolicyCommand;
import com.smartgiclaims.application.port.ledger.LedgerBackend;
import com.smartgiclaims.application.port.ledger.LedgerCapabilities;
import com.smartgiclaims.application.port.ledger.LedgerHealth;
import com.smartgiclaims.application.port.ledger.LedgerOperationRef;
import com.smartgiclaims.application.port.ledger.LedgerOperationStatus;
import com.smartgiclaims.application.port.ledger.LedgerPolicyRef;
import com.smartgiclaims.application.port.ledger.LedgerSubmission;
import com.smartgiclaims.application.port.ledger.ObservationCommand;
import com.smartgiclaims.application.port.ledger.OperationCursor;
import com.smartgiclaims.application.port.ledger.ReconciliationBatch;
import com.smartgiclaims.application.port.ledger.ReviewDecisionCommand;
import com.smartgiclaims.application.port.ledger.ReviewRequestCommand;
import com.smartgiclaims.application.port.ledger.SettlementCommand;
import com.smartgiclaims.application.port.persistence.PolicyLedgerBinding;
import com.smartgiclaims.application.port.persistence.PolicyLedgerBindingRepository;
import com.smartgiclaims.domain.ActorRef;
import com.smartgiclaims.domain.Money;
import com.smartgiclaims.domain.PolicyId;
import com.smartgiclaims.domain.PolicyStatus;
import com.smartgiclaims.domain.ReasonCode;
import java.time.Instant;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ListPoliciesByOwnerServiceTest {
  private static final ActorRef OWNER = new ActorRef("customer:owner");
  private static final PolicyId STALE =
      new PolicyId(UUID.fromString("00000000-0000-0000-0000-000000000001"));
  private static final PolicyId CURRENT =
      new PolicyId(UUID.fromString("00000000-0000-0000-0000-000000000002"));
  private static final Instant NOW = Instant.parse("2026-07-27T00:00:00Z");

  @Test
  void skipsStaleEphemeralMockStateWithoutHidingCurrentPolicies() {
    PolicyLedgerBinding stale = binding(STALE, NOW.minusSeconds(60));
    PolicyLedgerBinding current = binding(CURRENT, NOW);
    PolicyLedgerBindingRepository bindings = new FixedBindings(List.of(current, stale));
    GetPolicyStateService state =
        new GetPolicyStateService(ignored -> new StateOnlyLedger(), bindings);
    ListPoliciesByOwnerService service = new ListPoliciesByOwnerService(bindings, state);

    PolicySummaryPage result = service.list(OWNER, Optional.empty(), 20);

    assertEquals(1, result.items().size());
    assertEquals(CURRENT, result.items().getFirst().policyId());
  }

  @Test
  void skipsPoliciesBoundToAnUnavailableBackendWithoutFailingTheCollection() {
    PolicyLedgerBinding unreachable = binding(STALE, NOW.minusSeconds(60));
    PolicyLedgerBinding current = binding(CURRENT, NOW);
    PolicyLedgerBindingRepository bindings = new FixedBindings(List.of(current, unreachable));
    // Mirrors ClaimsLedgerRouter when a policy is bound to a backend this deployment does not
    // have configured, which is a normal consequence of per-policy ledger binding.
    GetPolicyStateService state =
        new GetPolicyStateService(
            ignored ->
                new StateOnlyLedger() {
                  @Override
                  public GovernedPolicyState getPolicyState(LedgerPolicyRef policyRef) {
                    if (policyRef.value().contains(STALE.value().toString())) {
                      throw new IllegalStateException("ledger adapter is not available: CANTON");
                    }
                    return super.getPolicyState(policyRef);
                  }
                },
            bindings);
    ListPoliciesByOwnerService service = new ListPoliciesByOwnerService(bindings, state);

    PolicySummaryPage result = service.list(OWNER, Optional.empty(), 20);

    assertEquals(1, result.items().size());
    assertEquals(CURRENT, result.items().getFirst().policyId());
  }

  private static PolicyLedgerBinding binding(PolicyId policyId, Instant boundAt) {
    return new PolicyLedgerBinding(
        policyId,
        OWNER,
        LedgerBackend.MOCK,
        "local",
        new LedgerPolicyRef("mock:policy:" + policyId.value()),
        "1",
        boundAt);
  }

  private record FixedBindings(List<PolicyLedgerBinding> values)
      implements PolicyLedgerBindingRepository {
    @Override
    public void saveImmutable(PolicyLedgerBinding binding) {
      throw new UnsupportedOperationException();
    }

    @Override
    public Optional<PolicyLedgerBinding> findByPolicyId(PolicyId policyId) {
      return values.stream().filter(value -> value.policyId().equals(policyId)).findFirst();
    }

    @Override
    public List<PolicyLedgerBinding> listByPolicyholder(
        ActorRef policyholder,
        Optional<Instant> boundBefore,
        Optional<PolicyId> policyIdBefore,
        int limit) {
      return values.stream().limit(limit).toList();
    }
  }

  private static class StateOnlyLedger implements ClaimsLedger {
    @Override
    public GovernedPolicyState getPolicyState(LedgerPolicyRef policyRef) {
      if (policyRef.value().contains(STALE.value().toString())) {
        throw new NoSuchElementException("policy was not found");
      }
      return new GovernedPolicyState(
          CURRENT,
          PolicyStatus.ACTIVE,
          Optional.empty(),
          Optional.empty(),
          ReasonCode.POLICY_ACTIVE,
          "weather-income-shield@1",
          Money.inr(150_000),
          NOW);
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
    public LedgerOperationStatus getOperation(LedgerOperationRef operationRef) {
      throw new UnsupportedOperationException();
    }

    @Override
    public ReconciliationBatch reconcileKnownOperations(OperationCursor cursor) {
      throw new UnsupportedOperationException();
    }
  }
}
