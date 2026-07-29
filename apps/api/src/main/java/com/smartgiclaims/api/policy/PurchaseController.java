package com.smartgiclaims.api.policy;

import com.smartgiclaims.api.security.RequestActorResolver;
import com.smartgiclaims.application.policy.PurchasePolicyInput;
import com.smartgiclaims.application.policy.PurchasePolicyService;
import com.smartgiclaims.domain.ActorRef;
import com.smartgiclaims.domain.OnboardingId;
import com.smartgiclaims.domain.PolicyId;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/v1/purchases")
class PurchaseController {
  private final PurchasePolicyService purchases;
  private final RequestActorResolver actors;
  private final ActorRef issuer;

  PurchaseController(
      PurchasePolicyService purchases,
      RequestActorResolver actors,
      @Value("${smartgi.ledger.issuer-ref}") String issuerRef) {
    this.purchases = purchases;
    this.actors = actors;
    this.issuer = new ActorRef(issuerRef);
  }

  @PostMapping
  @ResponseStatus(HttpStatus.ACCEPTED)
  PolicyIssuanceResponse purchase(
      @RequestHeader("Idempotency-Key") @NotBlank String idempotencyKey,
      @RequestHeader(value = "X-Actor-Ref", required = false) String developmentActorRef,
      Authentication authentication,
      @Valid @RequestBody PurchasePolicyRequest request) {
    return PolicyIssuanceResponse.from(
        purchases.purchase(
            new PurchasePolicyInput(
                new OnboardingId(request.onboardingId()),
                new PolicyId(request.policyId()),
                issuer,
                actors.resolve(authentication, developmentActorRef),
                idempotencyKey)));
  }
}
