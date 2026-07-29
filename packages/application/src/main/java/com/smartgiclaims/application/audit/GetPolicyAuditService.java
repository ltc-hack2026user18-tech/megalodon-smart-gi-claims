package com.smartgiclaims.application.audit;

import com.smartgiclaims.application.port.persistence.AuditEventReader;
import com.smartgiclaims.application.port.persistence.PolicyLedgerBindingRepository;
import com.smartgiclaims.domain.PolicyId;
import java.util.NoSuchElementException;
import java.util.Objects;

public final class GetPolicyAuditService {
  private final AuditEventReader audits;
  private final PolicyLedgerBindingRepository bindings;

  public GetPolicyAuditService(AuditEventReader audits, PolicyLedgerBindingRepository bindings) {
    this.audits = Objects.requireNonNull(audits, "audits must not be null");
    this.bindings = Objects.requireNonNull(bindings, "bindings must not be null");
  }

  public PolicyAudit get(PolicyId policyId) {
    Objects.requireNonNull(policyId, "policyId must not be null");
    if (bindings.findByPolicyId(policyId).isEmpty()) {
      throw new NoSuchElementException("policy was not found");
    }
    return new PolicyAudit(policyId, audits.findByPolicyId(policyId));
  }
}
