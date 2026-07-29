package com.smartgiclaims.application.port.ledger;

public record LedgerPolicyRef(String value) {
  public LedgerPolicyRef {
    value = LedgerValues.requireText(value, "value");
  }
}
