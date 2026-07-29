package com.smartgiclaims.api.operations;

import com.smartgiclaims.application.operations.OperationsWorkItem;
import com.smartgiclaims.application.operations.OperationsWorkItemPage;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

record OperationsWorkItemResponse(
    UUID policyId,
    String workItemType,
    String state,
    String reasonCode,
    boolean automationPaused,
    UUID reviewId,
    String reviewState,
    String payoutState,
    Instant createdAt,
    Instant updatedAt) {
  static OperationsWorkItemResponse from(OperationsWorkItem item) {
    return new OperationsWorkItemResponse(
        item.policyId().value(),
        item.workItemType(),
        item.state(),
        item.reasonCode().orElse(null),
        item.automationPaused(),
        item.reviewId().map(reviewId -> reviewId.value()).orElse(null),
        item.reviewState().orElse(null),
        item.payoutState().orElse(null),
        item.createdAt(),
        item.updatedAt());
  }
}

record OperationsWorkItemListResponse(
    List<OperationsWorkItemResponse> items, String nextCursor, int limit) {
  static OperationsWorkItemListResponse from(OperationsWorkItemPage page) {
    return new OperationsWorkItemListResponse(
        page.items().stream().map(OperationsWorkItemResponse::from).toList(),
        page.nextCursor().orElse(null),
        page.limit());
  }
}
