package com.smartgiclaims.api.quote;

import com.smartgiclaims.api.security.RequestActorResolver;
import com.smartgiclaims.application.quote.QuoteRequest;
import com.smartgiclaims.application.quote.QuoteService;
import com.smartgiclaims.domain.CoverWindow;
import com.smartgiclaims.domain.Money;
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
@RequestMapping("/api/v1/quotes")
class QuoteController {
  private final QuoteService quotes;
  private final RequestActorResolver actors;

  QuoteController(QuoteService quotes, RequestActorResolver actors) {
    this.quotes = quotes;
    this.actors = actors;
  }

  @PostMapping
  @ResponseStatus(HttpStatus.OK)
  QuoteResponse create(
      @RequestHeader("Idempotency-Key") @NotBlank String idempotencyKey,
      @RequestHeader(value = "X-Actor-Ref", required = false) String developmentActorRef,
      Authentication authentication,
      @Valid @RequestBody CreateQuoteRequest request) {
    return QuoteResponse.from(
        quotes.quote(
            new QuoteRequest(
                actors.resolve(authentication, developmentActorRef),
                request.productVersion(),
                request.locationBucket(),
                new CoverWindow(request.coverStartsAt(), request.coverEndsAt()),
                Money.inr(request.benefitMinorUnits()),
                idempotencyKey)));
  }
}
