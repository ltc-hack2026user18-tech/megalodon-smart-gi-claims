package com.smartgiclaims.conformance;

import java.util.List;

public record LedgerConformanceReport(String backend, List<String> passedScenarios) {
  public LedgerConformanceReport {
    passedScenarios = List.copyOf(passedScenarios);
  }
}
