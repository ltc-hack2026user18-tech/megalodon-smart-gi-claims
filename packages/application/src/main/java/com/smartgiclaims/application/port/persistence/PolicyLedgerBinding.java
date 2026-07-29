package com.smartgiclaims.application.port.persistence;

import com.smartgiclaims.application.port.ledger.LedgerBackend;
import com.smartgiclaims.application.port.ledger.LedgerPolicyRef;
import com.smartgiclaims.domain.ActorRef;
import com.smartgiclaims.domain.PolicyId;
import java.time.Instant;
import java.util.Objects;

public record PolicyLedgerBinding(
    PolicyId policyId,
    ActorRef policyholder,
    LedgerBackend backend,
    String network,
    LedgerPolicyRef policyRef,
    String contractSchemaVersion,
    Instant boundAt) {
  public PolicyLedgerBinding {
    Objects.requireNonNull(policyId, "policyId must not be null");
    Objects.requireNonNull(policyholder, "policyholder must not be null");
    Objects.requireNonNull(backend, "backend must not be null");
    network = requireText(network, "network");
    Objects.requireNonNull(policyRef, "policyRef must not be null");
    contractSchemaVersion = requireText(contractSchemaVersion, "contractSchemaVersion");
    Objects.requireNonNull(boundAt, "boundAt must not be null");
  }

  private static String requireText(String value, String name) {
    Objects.requireNonNull(value, name + " must not be null");
    if (value.isBlank()) {
      throw new IllegalArgumentException(name + " must not be blank");
    }
    return value;
  }
}
