package com.smartgiclaims.application.port.persistence;

import com.smartgiclaims.domain.PolicyId;
import java.util.List;

public interface AuditEventReader {
  List<AuditEvent> findByPolicyId(PolicyId policyId);
}
