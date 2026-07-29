package com.smartgiclaims.api.policy;

import com.smartgiclaims.application.notification.PolicyNotification;
import com.smartgiclaims.application.notification.PolicyNotifications;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

record PolicyNotificationsResponse(UUID policyId, List<NotificationItem> notifications) {
  static PolicyNotificationsResponse from(PolicyNotifications notifications) {
    return new PolicyNotificationsResponse(
        notifications.policyId().value(),
        notifications.notifications().stream().map(NotificationItem::from).toList());
  }

  record NotificationItem(
      UUID notificationId,
      List<String> channels,
      String template,
      String message,
      String deliveryStatus,
      Instant occurredAt) {
    static NotificationItem from(PolicyNotification notification) {
      return new NotificationItem(
          notification.notificationId(),
          notification.channels(),
          notification.template(),
          notification.message(),
          notification.deliveryStatus(),
          notification.occurredAt());
    }
  }
}
