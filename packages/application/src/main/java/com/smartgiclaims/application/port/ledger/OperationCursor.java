package com.smartgiclaims.application.port.ledger;

public record OperationCursor(String value) {
  public OperationCursor {
    value = LedgerValues.requireText(value, "value");
  }
}
