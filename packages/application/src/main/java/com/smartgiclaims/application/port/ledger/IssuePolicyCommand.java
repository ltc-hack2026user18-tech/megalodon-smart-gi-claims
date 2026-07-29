package com.smartgiclaims.application.port.ledger;

import com.smartgiclaims.domain.ActorRef;
import com.smartgiclaims.domain.CoverWindow;
import com.smartgiclaims.domain.Money;
import com.smartgiclaims.domain.PolicyId;

public record IssuePolicyCommand(
    PolicyId policyId,
    ActorRef issuer,
    ActorRef policyholder,
    String productVersion,
    CoverWindow coverWindow,
    String locationCommitment,
    int rainfallThresholdMillimetres,
    Money payoutCap,
    String metadataHash,
    String idempotencyKey) {
  public IssuePolicyCommand {
    policyId = LedgerValues.require(policyId, "policyId");
    issuer = LedgerValues.require(issuer, "issuer");
    policyholder = LedgerValues.require(policyholder, "policyholder");
    productVersion = LedgerValues.requireText(productVersion, "productVersion");
    coverWindow = LedgerValues.require(coverWindow, "coverWindow");
    locationCommitment = LedgerValues.requireText(locationCommitment, "locationCommitment");
    if (rainfallThresholdMillimetres < 0) {
      throw new IllegalArgumentException("rainfallThresholdMillimetres must not be negative");
    }
    payoutCap = LedgerValues.require(payoutCap, "payoutCap");
    metadataHash = LedgerValues.requireText(metadataHash, "metadataHash");
    idempotencyKey = LedgerValues.requireText(idempotencyKey, "idempotencyKey");
  }
}
