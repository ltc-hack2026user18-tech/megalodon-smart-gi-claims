package com.smartgiclaims.application.notification;

import com.smartgiclaims.domain.PolicyId;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public record PolicyNotification(
    UUID notificationId,
    PolicyId policyId,
    List<String> channels,
    String template,
    String message,
    String deliveryStatus,
    Instant occurredAt) {
  public PolicyNotification {
    Objects.requireNonNull(notificationId, "notificationId must not be null");
    Objects.requireNonNull(policyId, "policyId must not be null");
    channels = List.copyOf(channels);
    if (channels.isEmpty()) {
      throw new IllegalArgumentException("channels must not be empty");
    }
    template = requireText(template, "template");
    message = requireText(message, "message");
    deliveryStatus = requireText(deliveryStatus, "deliveryStatus");
    Objects.requireNonNull(occurredAt, "occurredAt must not be null");
  }

  private static String requireText(String value, String name) {
    Objects.requireNonNull(value, name + " must not be null");
    if (value.isBlank()) {
      throw new IllegalArgumentException(name + " must not be blank");
    }
    return value;
  }
}
