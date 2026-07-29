package com.smartgiclaims.api.security;

import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

@Component
public final class OperationsWorkItemsAccessAuthorizer {
  private static final Set<String> OIDC_AUTHORITIES =
      Set.of(
          "SCOPE_policy.read.all",
          "SCOPE_claims.review.write",
          "ROLE_OPERATIONS_VIEWER",
          "ROLE_CLAIMS_OPERATOR",
          "ROLE_CLAIMS_REVIEWER",
          "ROLE_CLAIMS_CHECKER",
          "ROLE_PAYOUT_OPERATOR",
          "ROLE_SECURITY_AUDITOR",
          "ROLE_PLATFORM_ADMIN");

  private final String authMode;

  OperationsWorkItemsAccessAuthorizer(@Value("${smartgi.auth.mode}") String authMode) {
    this.authMode = authMode;
  }

  public void authorize(Authentication authentication, String developmentActorRef) {
    if ("development".equalsIgnoreCase(authMode)) {
      if (developmentActorRef != null
          && (developmentActorRef.startsWith("operations-viewer:")
              || developmentActorRef.startsWith("claims-operator:")
              || developmentActorRef.startsWith("reviewer:")
              || developmentActorRef.startsWith("payout:")
              || developmentActorRef.startsWith("security-auditor:")
              || developmentActorRef.startsWith("platform-admin:"))) {
        return;
      }
      throw new AccessDeniedException("work-item discovery requires a workforce actor");
    }
    if (authentication != null
        && authentication.isAuthenticated()
        && authentication.getAuthorities().stream()
            .anyMatch(authority -> OIDC_AUTHORITIES.contains(authority.getAuthority()))) {
      return;
    }
    throw new AccessDeniedException("work-item discovery requires a workforce actor");
  }
}
