package com.smartgiclaims.application.port.persistence;

import com.smartgiclaims.domain.ActorRef;
import com.smartgiclaims.domain.PolicyId;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface PolicyLedgerBindingRepository {
  void saveImmutable(PolicyLedgerBinding binding);

  Optional<PolicyLedgerBinding> findByPolicyId(PolicyId policyId);

  List<PolicyLedgerBinding> listByPolicyholder(
      ActorRef policyholder,
      Optional<Instant> boundBefore,
      Optional<PolicyId> policyIdBefore,
      int limit);
}
