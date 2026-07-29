package com.smartgiclaims.api.platform;

import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component("policyDocumentStore")
final class DocumentStoreHealthIndicator implements HealthIndicator {
  private final JdbcClient jdbc;

  DocumentStoreHealthIndicator(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public Health health() {
    try {
      Integer available =
          jdbc.sql("SELECT 1 FROM policy_documents WHERE FALSE")
              .query(Integer.class)
              .optional()
              .orElse(1);
      return Health.up().withDetail("backend", "postgresql").withDetail("query", available).build();
    } catch (RuntimeException exception) {
      return Health.down(exception).withDetail("backend", "postgresql").build();
    }
  }
}
