package com.smartgiclaims.application.operations;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

public record OperationsWorkItemPage(
    List<OperationsWorkItem> items, Optional<String> nextCursor, int limit) {
  public OperationsWorkItemPage {
    Objects.requireNonNull(items, "items must not be null");
    items = List.copyOf(items);
    Objects.requireNonNull(nextCursor, "nextCursor must not be null");
    if (limit < 1 || limit > 50) {
      throw new IllegalArgumentException("limit must be between 1 and 50");
    }
  }
}
