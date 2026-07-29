package com.smartgiclaims.application.operations;

import com.smartgiclaims.application.port.persistence.OperationsWorkItemReader;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public final class ListOperationsWorkItemsService {
  private final OperationsWorkItemReader reader;

  public ListOperationsWorkItemsService(OperationsWorkItemReader reader) {
    this.reader = Objects.requireNonNull(reader, "reader must not be null");
  }

  public OperationsWorkItemPage list(
      Optional<String> type, Optional<String> status, Optional<String> cursor, int requestedLimit) {
    int limit = Math.min(Math.max(requestedLimit, 1), 50);
    Cursor decoded = Cursor.decode(cursor);
    List<OperationsWorkItem> page =
        reader.list(
            type.filter(value -> !value.isBlank()),
            status.filter(value -> !value.isBlank()),
            decoded.updatedBefore(),
            decoded.policyIdBefore(),
            limit + 1);
    boolean hasMore = page.size() > limit;
    List<OperationsWorkItem> slice = hasMore ? page.subList(0, limit) : page;
    Optional<String> next =
        hasMore
            ? Optional.of(
                Cursor.encode(
                    slice.get(slice.size() - 1).updatedAt(),
                    slice.get(slice.size() - 1).policyId().value()))
            : Optional.empty();
    return new OperationsWorkItemPage(List.copyOf(slice), next, limit);
  }

  private record Cursor(Optional<Instant> updatedBefore, Optional<UUID> policyIdBefore) {
    static Cursor decode(Optional<String> raw) {
      if (raw.isEmpty() || raw.get().isBlank()) {
        return new Cursor(Optional.empty(), Optional.empty());
      }
      String decoded = new String(Base64.getUrlDecoder().decode(raw.get()), StandardCharsets.UTF_8);
      String[] parts = decoded.split("\\|", 2);
      if (parts.length != 2) {
        throw new IllegalArgumentException("cursor is invalid");
      }
      return new Cursor(
          Optional.of(Instant.parse(parts[0])), Optional.of(UUID.fromString(parts[1])));
    }

    static String encode(Instant updatedAt, UUID policyId) {
      return Base64.getUrlEncoder()
          .withoutPadding()
          .encodeToString((updatedAt.toString() + "|" + policyId).getBytes(StandardCharsets.UTF_8));
    }
  }
}
