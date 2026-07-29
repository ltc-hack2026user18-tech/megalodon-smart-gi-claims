package com.smartgiclaims.application;

import com.smartgiclaims.domain.PolicyId;

public final class DuplicatePolicyException extends RuntimeException {
  public DuplicatePolicyException(PolicyId policyId) {
    super("policy has already been issued: " + policyId);
  }
}
