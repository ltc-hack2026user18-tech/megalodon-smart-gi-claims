package com.smartgiclaims.api.policy;

import com.smartgiclaims.domain.ActorRef;
import com.smartgiclaims.ledger.canton.CantonClaimsLedger;
import com.smartgiclaims.ledger.canton.CantonPartyConfiguration;
import java.time.Clock;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "smartgi.canton.enabled", havingValue = "true")
class CantonAdapterConfiguration {
  @Bean
  CantonClaimsLedger cantonClaimsLedger(
      Clock clock,
      @Value("${smartgi.canton.host}") String host,
      @Value("${smartgi.canton.port}") int port,
      @Value("${smartgi.canton.application-id}") String applicationId,
      @Value("${smartgi.canton.package-id}") String packageId,
      @Value("${smartgi.canton.timeout}") Duration timeout,
      @Value("${smartgi.ledger.issuer-ref}") String issuerRef,
      @Value("${smartgi.ledger.oracle-ref}") String oracleRef,
      @Value("${smartgi.ledger.reviewer-refs}") String reviewerRefs,
      @Value("${smartgi.ledger.payout-operator-ref}") String payoutOperatorRef,
      @Value("${smartgi.canton.policyholder-ref}") String policyholderRef,
      @Value("${smartgi.canton.issuer-party}") String issuerParty,
      @Value("${smartgi.canton.policyholder-party}") String policyholderParty,
      @Value("${smartgi.canton.oracle-party}") String oracleParty,
      @Value("${smartgi.canton.reviewer-parties}") String reviewerParties,
      @Value("${smartgi.canton.payout-operator-party}") String payoutOperatorParty) {
    ActorRef issuer = new ActorRef(issuerRef);
    ActorRef policyholder = new ActorRef(policyholderRef);
    ActorRef oracle = new ActorRef(oracleRef);
    ActorRef payoutOperator = new ActorRef(payoutOperatorRef);
    List<ActorRef> reviewers = actorRefs(reviewerRefs);
    List<String> cantonReviewers = values(reviewerParties);
    if (reviewers.size() != cantonReviewers.size()) {
      throw new IllegalArgumentException(
          "logical reviewer count must match Canton reviewer party count");
    }

    Map<ActorRef, String> partyIds = new LinkedHashMap<>();
    partyIds.put(issuer, issuerParty);
    partyIds.put(policyholder, policyholderParty);
    partyIds.put(oracle, oracleParty);
    partyIds.put(payoutOperator, payoutOperatorParty);
    for (int index = 0; index < reviewers.size(); index++) {
      partyIds.put(reviewers.get(index), cantonReviewers.get(index));
    }
    CantonPartyConfiguration parties =
        new CantonPartyConfiguration(partyIds, issuer, oracle, reviewers, payoutOperator);
    return new CantonClaimsLedger(
        host, port, applicationId, packageId, issuerParty, timeout, parties, clock);
  }

  private static List<ActorRef> actorRefs(String values) {
    return values(values).stream().map(ActorRef::new).toList();
  }

  private static List<String> values(String values) {
    return java.util.Arrays.stream(values.split(","))
        .map(String::trim)
        .filter(value -> !value.isBlank())
        .toList();
  }
}
