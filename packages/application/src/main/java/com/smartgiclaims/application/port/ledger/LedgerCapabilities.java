package com.smartgiclaims.application.port.ledger;

public record LedgerCapabilities(
    boolean selectiveDisclosure,
    boolean eventStream,
    boolean ledgerTime,
    boolean nativeMultiPartyAuthorization,
    boolean localExactRuntime,
    boolean cryptographicInclusionProof) {}
