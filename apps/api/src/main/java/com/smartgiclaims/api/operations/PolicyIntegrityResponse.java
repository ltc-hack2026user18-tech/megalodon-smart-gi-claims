package com.smartgiclaims.api.operations;

import com.smartgiclaims.application.integrity.PolicyIntegrity;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

record PolicyIntegrityResponse(
    UUID policyId,
    String stablePolicyReference,
    String issuingBackend,
    String ledgerNetwork,
    String contractSchemaVersion,
    Instant boundAt,
    String productVersion,
    String productDisplayName,
    String ruleVersion,
    String triggerType,
    String triggerUnit,
    int triggerThreshold,
    Instant coverStartsAt,
    Instant coverEndsAt,
    String policyStatus,
    String claimStatus,
    String payoutStatus,
    String reasonCode,
    Instant governedStateUpdatedAt,
    String documentCommitment,
    boolean documentDigestVerified,
    String latestUpdateReference,
    String latestUpdateAction,
    String latestUpdateStatus,
    boolean ledgerBindingImmutable,
    List<String> onLedgerFields,
    List<String> offLedgerFields) {
  static PolicyIntegrityResponse from(PolicyIntegrity integrity) {
    return new PolicyIntegrityResponse(
        integrity.policyId().value(),
        "POLICY-" + integrity.policyId().value(),
        integrity.issuingBackend().name(),
        integrity.ledgerNetwork(),
        integrity.contractSchemaVersion(),
        integrity.boundAt(),
        integrity.productVersion(),
        integrity.productDisplayName(),
        integrity.ruleVersion(),
        integrity.triggerType().name(),
        integrity.triggerUnit(),
        integrity.triggerThreshold(),
        integrity.coverStartsAt(),
        integrity.coverEndsAt(),
        integrity.policyStatus().name(),
        integrity.claimStatus().map(Enum::name).orElse(null),
        integrity.payoutStatus().map(Enum::name).orElse(null),
        integrity.reasonCode().name(),
        integrity.governedStateUpdatedAt(),
        integrity.documentCommitment(),
        integrity.documentDigestVerified(),
        integrity.latestUpdateReference().map(UUID::toString).orElse(null),
        integrity.latestUpdateAction().map(Enum::name).orElse(null),
        integrity.latestUpdateStatus().map(Enum::name).orElse(null),
        integrity.ledgerBindingImmutable(),
        integrity.onLedgerFields(),
        integrity.offLedgerFields());
  }
}
