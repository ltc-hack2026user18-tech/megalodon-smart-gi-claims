package com.smartgiclaims.application.policy;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

public record PolicySummaryPage(List<PolicySummary> items, Optional<String> nextCursor, int limit) {
  public PolicySummaryPage {
    Objects.requireNonNull(items, "items must not be null");
    items = List.copyOf(items);
    Objects.requireNonNull(nextCursor, "nextCursor must not be null");
    if (limit < 1 || limit > 50) {
      throw new IllegalArgumentException("limit must be between 1 and 50");
    }
  }
}
