package com.smartgiclaims.application.port.persistence;

import com.smartgiclaims.application.operations.OperationsMetrics;

public interface OperationsMetricsReader {
  OperationsMetrics read();
}
