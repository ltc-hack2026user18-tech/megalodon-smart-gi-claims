package com.smartgiclaims.application.port.ledger;

@FunctionalInterface
public interface ClaimsLedgerRouter {
  ClaimsLedger forBackend(LedgerBackend backend);
}
