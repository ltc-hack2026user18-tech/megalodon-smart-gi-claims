package com.smartgiclaims.application.notification;

import com.smartgiclaims.domain.PolicyId;
import java.util.List;
import java.util.Objects;

public record PolicyNotifications(PolicyId policyId, List<PolicyNotification> notifications) {
  public PolicyNotifications {
    Objects.requireNonNull(policyId, "policyId must not be null");
    notifications = List.copyOf(notifications);
  }
}
