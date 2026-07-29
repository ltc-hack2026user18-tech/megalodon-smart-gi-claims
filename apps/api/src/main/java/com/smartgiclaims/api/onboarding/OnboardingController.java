package com.smartgiclaims.api.onboarding;

import com.smartgiclaims.api.security.RequestActorResolver;
import com.smartgiclaims.application.onboarding.OnboardingRequest;
import com.smartgiclaims.application.onboarding.OnboardingService;
import com.smartgiclaims.domain.QuoteId;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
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
@RequestMapping("/api/v1/onboarding")
class OnboardingController {
  private final OnboardingService onboarding;
  private final RequestActorResolver actors;

  OnboardingController(OnboardingService onboarding, RequestActorResolver actors) {
    this.onboarding = onboarding;
    this.actors = actors;
  }

  @PostMapping
  @ResponseStatus(HttpStatus.OK)
  OnboardingResponse complete(
      @RequestHeader("Idempotency-Key") @NotBlank String idempotencyKey,
      @RequestHeader(value = "X-Actor-Ref", required = false) String developmentActorRef,
      Authentication authentication,
      @Valid @RequestBody CompleteOnboardingRequest request) {
    return OnboardingResponse.from(
        onboarding.complete(
            new OnboardingRequest(
                new QuoteId(request.quoteId()),
                actors.resolve(authentication, developmentActorRef),
                request.consentVersion(),
                request.consentHash(),
                request.payoutInstrumentTokenHash(),
                idempotencyKey)));
  }
}
