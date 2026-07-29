package com.smartgiclaims.application.operations;

import com.smartgiclaims.application.port.persistence.OperationsMetricsReader;
import java.util.Objects;

public final class GetOperationsMetricsService {
  private final OperationsMetricsReader metrics;

  public GetOperationsMetricsService(OperationsMetricsReader metrics) {
    this.metrics = Objects.requireNonNull(metrics, "metrics must not be null");
  }

  public OperationsMetrics get() {
    return metrics.read();
  }
}
