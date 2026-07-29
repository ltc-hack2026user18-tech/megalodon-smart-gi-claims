package com.smartgiclaims.api.security;

import com.smartgiclaims.application.port.persistence.PolicyLedgerBindingRepository;
import com.smartgiclaims.domain.ActorRef;
import com.smartgiclaims.domain.PolicyId;
import java.util.NoSuchElementException;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

@Component
public final class PolicyAccessAuthorizer {
  private static final Set<String> PRIVILEGED_AUTHORITIES =
      Set.of(
          "SCOPE_policy.read.all",
          "ROLE_OPERATIONS_VIEWER",
          "ROLE_CLAIMS_OPERATOR",
          "ROLE_CLAIMS_REVIEWER",
          "ROLE_CLAIMS_CHECKER",
          "ROLE_PAYOUT_OPERATOR",
          "ROLE_SECURITY_AUDITOR",
          "ROLE_PLATFORM_ADMIN");

  private final String authMode;
  private final PolicyLedgerBindingRepository bindings;

  PolicyAccessAuthorizer(
      @Value("${smartgi.auth.mode}") String authMode, PolicyLedgerBindingRepository bindings) {
    this.authMode = authMode;
    this.bindings = bindings;
  }

  public void authorize(
      PolicyId policyId, Authentication authentication, String developmentActorRef) {
    var binding =
        bindings
            .findByPolicyId(policyId)
            .orElseThrow(() -> new NoSuchElementException("policy was not found"));
    if ("development".equalsIgnoreCase(authMode)) {
      if (developmentActorRef == null || developmentActorRef.isBlank()) {
        throw new AccessDeniedException("policy access requires an actor");
      }
      ActorRef actor = new ActorRef(developmentActorRef);
      if (binding.policyholder().equals(actor) || privilegedDevelopmentActor(developmentActorRef)) {
        return;
      }
      throw new AccessDeniedException("actor cannot access this policy");
    }
    if (authentication == null || !authentication.isAuthenticated()) {
      throw new AccessDeniedException("authenticated actor is required");
    }
    if (binding.policyholder().equals(new ActorRef(authentication.getName()))
        || authentication.getAuthorities().stream()
            .anyMatch(authority -> PRIVILEGED_AUTHORITIES.contains(authority.getAuthority()))) {
      return;
    }
    throw new AccessDeniedException("actor cannot access this policy");
  }

  private static boolean privilegedDevelopmentActor(String actor) {
    return actor.startsWith("operations-viewer:")
        || actor.startsWith("claims-operator:")
        || actor.startsWith("reviewer:")
        || actor.startsWith("payout:")
        || actor.startsWith("security-auditor:")
        || actor.startsWith("platform-admin:");
  }
}
