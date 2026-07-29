package com.smartgiclaims.application.policy;

import com.smartgiclaims.application.port.ledger.ClaimsLedgerRouter;
import com.smartgiclaims.application.port.ledger.GovernedPolicyState;
import com.smartgiclaims.application.port.persistence.PolicyLedgerBinding;
import com.smartgiclaims.application.port.persistence.PolicyLedgerBindingRepository;
import com.smartgiclaims.domain.PolicyId;
import java.util.NoSuchElementException;
import java.util.Objects;

public final class GetPolicyStateService {
  private final ClaimsLedgerRouter ledgers;
  private final PolicyLedgerBindingRepository bindings;

  public GetPolicyStateService(ClaimsLedgerRouter ledgers, PolicyLedgerBindingRepository bindings) {
    this.ledgers = Objects.requireNonNull(ledgers, "ledgers must not be null");
    this.bindings = Objects.requireNonNull(bindings, "bindings must not be null");
  }

  public GovernedPolicyState get(PolicyId policyId) {
    PolicyLedgerBinding binding =
        bindings
            .findByPolicyId(policyId)
            .orElseThrow(() -> new NoSuchElementException("policy was not found"));
    return ledgers.forBackend(binding.backend()).getPolicyState(binding.policyRef());
  }
}
