package com.smartgiclaims.application.port.persistence;

import com.smartgiclaims.application.document.PolicyDocument;
import com.smartgiclaims.domain.PolicyId;
import java.util.Optional;

public interface PolicyDocumentRepository {
  Optional<PolicyDocument> find(PolicyId policyId);

  PolicyDocument saveImmutable(PolicyDocument document);
}
