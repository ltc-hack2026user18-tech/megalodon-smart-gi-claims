package com.smartgiclaims.application.port.ledger;

import java.time.Instant;

public record LedgerHealth(boolean available, String code, Instant checkedAt) {
  public LedgerHealth {
    code = LedgerValues.requireText(code, "code");
    checkedAt = LedgerValues.require(checkedAt, "checkedAt");
  }
}
