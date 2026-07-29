package com.smartgiclaims.application.automation;

import com.smartgiclaims.application.port.IdGenerator;
import com.smartgiclaims.application.port.TransactionRunner;
import com.smartgiclaims.application.port.persistence.AuditEvent;
import com.smartgiclaims.application.port.persistence.AuditEventRepository;
import com.smartgiclaims.application.port.persistence.PolicyAutomationRepository;
import com.smartgiclaims.application.port.persistence.PolicyLedgerBindingRepository;
import com.smartgiclaims.domain.ActorRef;
import com.smartgiclaims.domain.PolicyId;
import java.time.Clock;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;

public final class PolicyAutomationService {
  private final PolicyAutomationRepository automation;
  private final PolicyLedgerBindingRepository bindings;
  private final AuditEventRepository audits;
  private final TransactionRunner transactions;
  private final IdGenerator ids;
  private final Clock clock;

  public PolicyAutomationService(
      PolicyAutomationRepository automation,
      PolicyLedgerBindingRepository bindings,
      AuditEventRepository audits,
      TransactionRunner transactions,
      IdGenerator ids,
      Clock clock) {
    this.automation = Objects.requireNonNull(automation, "automation must not be null");
    this.bindings = Objects.requireNonNull(bindings, "bindings must not be null");
    this.audits = Objects.requireNonNull(audits, "audits must not be null");
    this.transactions = Objects.requireNonNull(transactions, "transactions must not be null");
    this.ids = Objects.requireNonNull(ids, "ids must not be null");
    this.clock = Objects.requireNonNull(clock, "clock must not be null");
  }

  public Optional<PolicyAutomationState> get(PolicyId policyId) {
    requirePolicy(policyId);
    return automation.find(policyId);
  }

  public PolicyAutomationState pause(PolicyId policyId, ActorRef actor, String reasonHash) {
    return change(policyId, actor, reasonHash, true);
  }

  public PolicyAutomationState resume(PolicyId policyId, ActorRef actor, String reasonHash) {
    return change(policyId, actor, reasonHash, false);
  }

  public boolean isPaused(PolicyId policyId) {
    return automation.find(policyId).map(PolicyAutomationState::paused).orElse(false);
  }

  private PolicyAutomationState change(
      PolicyId policyId, ActorRef actor, String reasonHash, boolean paused) {
    requirePolicy(policyId);
    Objects.requireNonNull(actor, "actor must not be null");
    if (reasonHash == null || reasonHash.isBlank() || !reasonHash.startsWith("sha256:")) {
      throw new IllegalArgumentException("reasonHash must be a SHA-256 reference");
    }
    PolicyAutomationState before = automation.find(policyId).orElse(null);
    PolicyAutomationState candidate =
        new PolicyAutomationState(policyId, paused, reasonHash, actor, clock.instant());
    final PolicyAutomationState[] stored = new PolicyAutomationState[1];
    transactions.run(
        () -> {
          stored[0] = automation.save(candidate);
          audits.append(audit(before, stored[0]));
        });
    return stored[0];
  }

  private AuditEvent audit(PolicyAutomationState before, PolicyAutomationState after) {
    String actorValue = after.changedBy().value();
    int separator = actorValue.indexOf(':');
    String actorType = separator > 0 ? actorValue.substring(0, separator) : "authenticated";
    String actorId = separator > 0 ? actorValue.substring(separator + 1) : actorValue;
    return new AuditEvent(
        ids.nextUuid(),
        after.updatedAt(),
        "automation:" + after.policyId(),
        actorType,
        actorId,
        after.paused() ? "PAUSE_AUTOMATION" : "RESUME_AUTOMATION",
        "POLICY",
        after.policyId(),
        Optional.of(before != null && before.paused() ? "PAUSED" : "ACTIVE"),
        Optional.of(after.paused() ? "PAUSED" : "ACTIVE"),
        Optional.empty(),
        after.reasonHash(),
        Optional.empty(),
        Optional.empty(),
        Optional.empty(),
        "SUCCEEDED");
  }

  private void requirePolicy(PolicyId policyId) {
    Objects.requireNonNull(policyId, "policyId must not be null");
    if (bindings.findByPolicyId(policyId).isEmpty()) {
      throw new NoSuchElementException("policy was not found");
    }
  }
}
