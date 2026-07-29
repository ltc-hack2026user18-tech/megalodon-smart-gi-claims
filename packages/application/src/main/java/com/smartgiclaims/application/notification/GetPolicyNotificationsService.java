package com.smartgiclaims.application.notification;

import com.smartgiclaims.application.port.persistence.PolicyLedgerBindingRepository;
import com.smartgiclaims.application.port.persistence.PolicyTimelineReader;
import com.smartgiclaims.application.timeline.PolicyTimelineEntry;
import com.smartgiclaims.application.timeline.PolicyTimelineStatus;
import com.smartgiclaims.domain.PolicyId;
import com.smartgiclaims.domain.ReasonCode;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public final class GetPolicyNotificationsService {
  private static final List<String> CHANNELS = List.of("SMS", "WHATSAPP");

  private final PolicyTimelineReader timeline;
  private final PolicyLedgerBindingRepository bindings;

  public GetPolicyNotificationsService(
      PolicyTimelineReader timeline, PolicyLedgerBindingRepository bindings) {
    this.timeline = Objects.requireNonNull(timeline, "timeline must not be null");
    this.bindings = Objects.requireNonNull(bindings, "bindings must not be null");
  }

  public PolicyNotifications get(PolicyId policyId) {
    Objects.requireNonNull(policyId, "policyId must not be null");
    if (bindings.findByPolicyId(policyId).isEmpty()) {
      throw new NoSuchElementException("policy was not found");
    }
    List<PolicyNotification> notifications =
        timeline.findByPolicyId(policyId).stream()
            .filter(GetPolicyNotificationsService::isNotifiable)
            .map(entry -> notification(policyId, entry))
            .toList();
    return new PolicyNotifications(policyId, notifications);
  }

  private static boolean isNotifiable(PolicyTimelineEntry entry) {
    return entry.status() == PolicyTimelineStatus.FINALIZED
        || entry.status() == PolicyTimelineStatus.REJECTED
        || entry.status() == PolicyTimelineStatus.SUCCEEDED
        || entry.status() == PolicyTimelineStatus.FAILED;
  }

  private static PolicyNotification notification(PolicyId policyId, PolicyTimelineEntry entry) {
    Message message = message(entry);
    UUID notificationId =
        UUID.nameUUIDFromBytes(
            ("notification:" + entry.entryId()).getBytes(StandardCharsets.UTF_8));
    return new PolicyNotification(
        notificationId,
        policyId,
        CHANNELS,
        message.template(),
        message.text(),
        "SIMULATED_DELIVERED",
        entry.completedAt().orElse(entry.occurredAt()));
  }

  private static Message message(PolicyTimelineEntry entry) {
    return switch (entry.action()) {
      case ISSUE_POLICY ->
          new Message("POLICY_ACTIVE", "Your Weather Income Shield cover is active.");
      case SUBMIT_OBSERVATION -> observationMessage(entry.reasonCode());
      case REQUEST_REVIEW ->
          new Message("REVIEW_REQUESTED", "Your claim review request was recorded.");
      case SUBMIT_REVIEW_DECISION -> reviewMessage(entry.reasonCode());
      case INITIATE_PAYOUT ->
          entry.status() == PolicyTimelineStatus.SUCCEEDED
              ? new Message("PAYOUT_SENT", "Your claim payment was sent successfully.")
              : new Message(
                  "PAYOUT_RETRY", "Your claim payment needs a retry. Your claim remains eligible.");
      case RECORD_SETTLEMENT ->
          entry.reasonCode().equals(Optional.of(ReasonCode.CLAIM_SETTLED))
              ? new Message("CLAIM_SETTLED", "Your claim is settled.")
              : new Message(
                  "PAYOUT_FAILED", "The payment attempt failed. Your approved claim remains open.");
    };
  }

  private static Message observationMessage(Optional<ReasonCode> reasonCode) {
    if (reasonCode.equals(Optional.of(ReasonCode.THRESHOLD_MET))) {
      return new Message(
          "CLAIM_AUTHORIZED", "The weather trigger was met. Your claim is approved.");
    }
    if (reasonCode.equals(Optional.of(ReasonCode.OUTSIDE_COVER_WINDOW))) {
      return new Message("CLAIM_DENIED_WINDOW", "The weather event was outside your cover period.");
    }
    if (reasonCode.equals(Optional.of(ReasonCode.THRESHOLD_NOT_MET))) {
      return new Message(
          "CLAIM_DENIED_THRESHOLD", "The weather trigger was not met. You can request a review.");
    }
    return new Message("CLAIM_UPDATE", "Your weather claim has a new status.");
  }

  private static Message reviewMessage(Optional<ReasonCode> reasonCode) {
    if (reasonCode.equals(Optional.of(ReasonCode.REVIEW_APPROVED))) {
      return new Message("REVIEW_APPROVED", "Two reviewers approved your claim.");
    }
    if (reasonCode.equals(Optional.of(ReasonCode.REVIEW_DENIED))) {
      return new Message("REVIEW_DENIED", "Your claim review was not approved.");
    }
    return new Message(
        "REVIEW_PENDING", "One review approval was recorded. A second reviewer is required.");
  }

  private record Message(String template, String text) {}
}
