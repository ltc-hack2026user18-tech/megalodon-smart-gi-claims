package com.smartgiclaims.application.policy;

import com.smartgiclaims.application.port.ledger.GovernedPolicyState;
import com.smartgiclaims.application.port.persistence.PolicyLedgerBinding;
import com.smartgiclaims.application.port.persistence.PolicyLedgerBindingRepository;
import com.smartgiclaims.domain.ActorRef;
import com.smartgiclaims.domain.PolicyId;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public final class ListPoliciesByOwnerService {
  private final PolicyLedgerBindingRepository bindings;
  private final GetPolicyStateService policyState;

  public ListPoliciesByOwnerService(
      PolicyLedgerBindingRepository bindings, GetPolicyStateService policyState) {
    this.bindings = Objects.requireNonNull(bindings, "bindings must not be null");
    this.policyState = Objects.requireNonNull(policyState, "policyState must not be null");
  }

  public PolicySummaryPage list(ActorRef owner, Optional<String> cursor, int requestedLimit) {
    Objects.requireNonNull(owner, "owner must not be null");
    int limit = Math.min(Math.max(requestedLimit, 1), 50);
    Cursor decoded = Cursor.decode(cursor);
    List<PolicyLedgerBinding> page =
        bindings.listByPolicyholder(
            owner, decoded.boundBefore(), decoded.policyIdBefore(), limit + 1);
    boolean hasMore = page.size() > limit;
    List<PolicyLedgerBinding> slice = hasMore ? page.subList(0, limit) : page;
    List<PolicySummary> items = new ArrayList<>(slice.size());
    for (PolicyLedgerBinding binding : slice) {
      try {
        GovernedPolicyState state = policyState.get(binding.policyId());
        items.add(
            new PolicySummary(
                state.policyId(),
                state.productVersion(),
                state.policyStatus(),
                state.claimStatus(),
                state.payoutStatus(),
                state.reasonCode(),
                state.payoutAmount(),
                state.updatedAt()));
      } catch (NoSuchElementException | IllegalStateException unavailableState) {
        // A policy summary must never take down the collection.
        //
        // Two cases are expected and both degrade to omission rather than failure:
        //   - a mock adapter loses ephemeral state on restart while its durable binding remains;
        //   - a policy is bound to a backend this deployment does not have configured, which is a
        //     normal consequence of per-policy ledger binding across environments.
        //
        // Direct policy reads still fail closed, so nothing is silently substituted.
      }
    }
    Optional<String> next =
        hasMore
            ? Optional.of(
                Cursor.encode(
                    slice.get(slice.size() - 1).boundAt(), slice.get(slice.size() - 1).policyId()))
            : Optional.empty();
    return new PolicySummaryPage(items, next, limit);
  }

  private record Cursor(Optional<Instant> boundBefore, Optional<PolicyId> policyIdBefore) {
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
          Optional.of(Instant.parse(parts[0])),
          Optional.of(new PolicyId(UUID.fromString(parts[1]))));
    }

    static String encode(Instant boundAt, PolicyId policyId) {
      return Base64.getUrlEncoder()
          .withoutPadding()
          .encodeToString(
              (boundAt.toString() + "|" + policyId.value()).getBytes(StandardCharsets.UTF_8));
    }
  }
}
