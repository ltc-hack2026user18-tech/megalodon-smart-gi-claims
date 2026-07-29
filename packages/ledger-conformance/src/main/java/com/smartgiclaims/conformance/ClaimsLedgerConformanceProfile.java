package com.smartgiclaims.conformance;

import com.smartgiclaims.application.port.ledger.ClaimsLedger;
import com.smartgiclaims.domain.ActorRef;
import java.time.Instant;
import java.util.Objects;

public record ClaimsLedgerConformanceProfile(
    String backend,
    ClaimsLedger ledger,
    ActorRef issuer,
    ActorRef policyholder,
    ActorRef oracle,
    ActorRef reviewerMaker,
    ActorRef reviewerChecker,
    ActorRef payoutOperator,
    Instant startsAt) {
  public ClaimsLedgerConformanceProfile {
    backend = requireText(backend, "backend");
    Objects.requireNonNull(ledger, "ledger must not be null");
    Objects.requireNonNull(issuer, "issuer must not be null");
    Objects.requireNonNull(policyholder, "policyholder must not be null");
    Objects.requireNonNull(oracle, "oracle must not be null");
    Objects.requireNonNull(reviewerMaker, "reviewerMaker must not be null");
    Objects.requireNonNull(reviewerChecker, "reviewerChecker must not be null");
    Objects.requireNonNull(payoutOperator, "payoutOperator must not be null");
    Objects.requireNonNull(startsAt, "startsAt must not be null");
  }

  private static String requireText(String value, String name) {
    Objects.requireNonNull(value, name + " must not be null");
    if (value.isBlank()) {
      throw new IllegalArgumentException(name + " must not be blank");
    }
    return value;
  }
}
