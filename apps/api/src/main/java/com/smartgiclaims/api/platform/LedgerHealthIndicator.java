package com.smartgiclaims.api.platform;

import com.smartgiclaims.application.port.ledger.ClaimsLedger;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.stereotype.Component;

@Component("claimsLedgerHealthIndicator")
final class LedgerHealthIndicator implements HealthIndicator {
  private final ClaimsLedger ledger;

  LedgerHealthIndicator(ClaimsLedger ledger) {
    this.ledger = ledger;
  }

  @Override
  public Health health() {
    var health = ledger.healthCheck();
    Health.Builder result = health.available() ? Health.up() : Health.down();
    return result
        .withDetail("code", health.code())
        .withDetail("checkedAt", health.checkedAt().toString())
        .withDetail("selectiveDisclosure", ledger.capabilities().selectiveDisclosure())
        .withDetail("eventStream", ledger.capabilities().eventStream())
        .build();
  }
}
