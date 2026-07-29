package com.smartgiclaims.ledger.canton;

import com.smartgiclaims.domain.ActorRef;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public record CantonPartyConfiguration(
    Map<ActorRef, String> partyIds,
    ActorRef issuer,
    ActorRef oracle,
    List<ActorRef> reviewers,
    ActorRef payoutOperator) {
  public CantonPartyConfiguration {
    partyIds = Map.copyOf(Objects.requireNonNull(partyIds, "partyIds must not be null"));
    issuer = Objects.requireNonNull(issuer, "issuer must not be null");
    oracle = Objects.requireNonNull(oracle, "oracle must not be null");
    reviewers = List.copyOf(Objects.requireNonNull(reviewers, "reviewers must not be null"));
    if (reviewers.size() < 2) {
      throw new IllegalArgumentException("at least two reviewers are required");
    }
    payoutOperator = Objects.requireNonNull(payoutOperator, "payoutOperator must not be null");
    resolve(partyIds, issuer);
    resolve(partyIds, oracle);
    for (ActorRef reviewer : reviewers) {
      resolve(partyIds, reviewer);
    }
    resolve(partyIds, payoutOperator);
  }

  public String resolve(ActorRef actor) {
    return resolve(partyIds, Objects.requireNonNull(actor, "actor must not be null"));
  }

  private static String resolve(Map<ActorRef, String> partyIds, ActorRef actor) {
    String party = partyIds.get(actor);
    if (party == null || party.isBlank()) {
      throw new IllegalArgumentException(
          "no Canton party is configured for actor: " + actor.value());
    }
    return party;
  }
}
