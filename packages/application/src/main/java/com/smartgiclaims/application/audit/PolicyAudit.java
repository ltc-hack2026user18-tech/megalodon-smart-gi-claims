package com.smartgiclaims.application.audit;

import com.smartgiclaims.application.port.persistence.AuditEvent;
import com.smartgiclaims.domain.PolicyId;
import java.util.List;
import java.util.Objects;

public record PolicyAudit(PolicyId policyId, List<AuditEvent> events) {
  public PolicyAudit {
    Objects.requireNonNull(policyId, "policyId must not be null");
    events = List.copyOf(Objects.requireNonNull(events, "events must not be null"));
  }
}
