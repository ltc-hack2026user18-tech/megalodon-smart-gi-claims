package com.smartgiclaims.application.port.persistence;

import com.smartgiclaims.application.operations.OperationsWorkItem;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OperationsWorkItemReader {
  List<OperationsWorkItem> list(
      Optional<String> type,
      Optional<String> status,
      Optional<Instant> updatedBefore,
      Optional<UUID> policyIdBefore,
      int limit);
}
