package com.smartgiclaims.application.integrity;

import com.smartgiclaims.application.port.ledger.LedgerBackend;
import com.smartgiclaims.application.product.TriggerType;
import com.smartgiclaims.application.timeline.PolicyTimelineAction;
import com.smartgiclaims.application.timeline.PolicyTimelineStatus;
import com.smartgiclaims.domain.ClaimStatus;
import com.smartgiclaims.domain.PayoutStatus;
import com.smartgiclaims.domain.PolicyId;
import com.smartgiclaims.domain.PolicyStatus;
import com.smartgiclaims.domain.ReasonCode;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public record PolicyIntegrity(
    PolicyId policyId,
    LedgerBackend issuingBackend,
    String ledgerNetwork,
    String contractSchemaVersion,
    Instant boundAt,
    String productVersion,
    String productDisplayName,
    String ruleVersion,
    TriggerType triggerType,
    String triggerUnit,
    int triggerThreshold,
    Instant coverStartsAt,
    Instant coverEndsAt,
    PolicyStatus policyStatus,
    Optional<ClaimStatus> claimStatus,
    Optional<PayoutStatus> payoutStatus,
    ReasonCode reasonCode,
    Instant governedStateUpdatedAt,
    String documentCommitment,
    boolean documentDigestVerified,
    Optional<UUID> latestUpdateReference,
    Optional<PolicyTimelineAction> latestUpdateAction,
    Optional<PolicyTimelineStatus> latestUpdateStatus,
    boolean ledgerBindingImmutable,
    List<String> onLedgerFields,
    List<String> offLedgerFields) {}
