package com.smartgiclaims.application.port.persistence;

import com.smartgiclaims.application.automation.PolicyAutomationState;
import com.smartgiclaims.domain.PolicyId;
import java.util.Optional;

public interface PolicyAutomationRepository {
  Optional<PolicyAutomationState> find(PolicyId policyId);

  PolicyAutomationState save(PolicyAutomationState state);
}
