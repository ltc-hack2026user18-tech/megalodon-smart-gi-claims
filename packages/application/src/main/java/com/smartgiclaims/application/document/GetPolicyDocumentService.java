package com.smartgiclaims.application.document;

import com.smartgiclaims.application.port.persistence.PolicyDocumentRepository;
import com.smartgiclaims.application.port.persistence.PolicyLedgerBindingRepository;
import com.smartgiclaims.domain.PolicyId;
import java.util.NoSuchElementException;
import java.util.Objects;

public final class GetPolicyDocumentService {
  private final PolicyDocumentRepository documents;
  private final PolicyLedgerBindingRepository bindings;

  public GetPolicyDocumentService(
      PolicyDocumentRepository documents, PolicyLedgerBindingRepository bindings) {
    this.documents = Objects.requireNonNull(documents, "documents must not be null");
    this.bindings = Objects.requireNonNull(bindings, "bindings must not be null");
  }

  public PolicyDocument get(PolicyId policyId) {
    if (bindings.findByPolicyId(policyId).isEmpty()) {
      throw new NoSuchElementException("policy was not found");
    }
    return documents
        .find(policyId)
        .orElseThrow(() -> new NoSuchElementException("document was not found"));
  }
}
