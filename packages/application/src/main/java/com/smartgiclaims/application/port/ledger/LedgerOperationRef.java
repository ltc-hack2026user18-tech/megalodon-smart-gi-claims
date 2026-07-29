package com.smartgiclaims.application.port.ledger;

public record LedgerOperationRef(String value) {
  public LedgerOperationRef {
    value = LedgerValues.requireText(value, "value");
  }
}
