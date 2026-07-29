package com.smartgiclaims.ledger.canton;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class CantonPersistenceCompatibilityTest {
  @Test
  void createsPolicyForRestartRecoveryWhenConfigured() {
    Configuration configuration = configuration();

    var result =
        CantonPolicyRoundTrip.createAndRead(
            configuration.host(),
            configuration.port(),
            configuration.packageId(),
            configuration.issuer(),
            configuration.policyholder(),
            configuration.oracle(),
            configuration.reviewerMaker(),
            configuration.reviewerChecker(),
            configuration.payoutOperator(),
            configuration.outsider(),
            configuration.policyId(),
            Duration.ofSeconds(30));

    assertTrue(result.policyholderVisible());
    assertFalse(result.outsiderVisible());
    System.out.println("CANTON_RECOVERY_CONTRACT_ID=" + result.contractId());
  }

  @Test
  void readsSamePolicyAfterRestartWhenConfigured() {
    Configuration configuration = configuration();
    String expectedContractId = System.getenv("CANTON_EXPECTED_CONTRACT_ID");
    Assumptions.assumeTrue(expectedContractId != null && !expectedContractId.isBlank());

    var result =
        CantonPolicyRoundTrip.readExisting(
            configuration.host(),
            configuration.port(),
            configuration.packageId(),
            configuration.issuer(),
            configuration.policyholder(),
            configuration.outsider(),
            configuration.policyId(),
            Duration.ofSeconds(30));

    assertEquals(expectedContractId, result.contractId());
    assertTrue(result.policyholderVisible());
    assertFalse(result.outsiderVisible());
  }

  private static Configuration configuration() {
    String host = System.getenv("CANTON_LEDGER_API_HOST");
    String packageId = System.getenv("CANTON_POLICY_PACKAGE_ID");
    String issuer = System.getenv("CANTON_ISSUER_PARTY");
    String policyholder = System.getenv("CANTON_POLICYHOLDER_PARTY");
    String oracle = System.getenv("CANTON_ORACLE_PARTY");
    String reviewerMaker = System.getenv("CANTON_REVIEWER_MAKER_PARTY");
    String reviewerChecker = System.getenv("CANTON_REVIEWER_CHECKER_PARTY");
    String payoutOperator = System.getenv("CANTON_PAYOUT_OPERATOR_PARTY");
    String outsider = System.getenv("CANTON_OUTSIDER_PARTY");
    String policyId = System.getenv("CANTON_RECOVERY_POLICY_ID");
    Assumptions.assumeTrue(
        host != null
            && !host.isBlank()
            && packageId != null
            && issuer != null
            && policyholder != null
            && oracle != null
            && reviewerMaker != null
            && reviewerChecker != null
            && payoutOperator != null
            && outsider != null
            && policyId != null
            && !policyId.isBlank());
    int port = Integer.parseInt(System.getenv().getOrDefault("CANTON_LEDGER_API_PORT", "5011"));
    return new Configuration(
        host,
        port,
        packageId,
        issuer,
        policyholder,
        oracle,
        reviewerMaker,
        reviewerChecker,
        payoutOperator,
        outsider,
        policyId);
  }

  private record Configuration(
      String host,
      int port,
      String packageId,
      String issuer,
      String policyholder,
      String oracle,
      String reviewerMaker,
      String reviewerChecker,
      String payoutOperator,
      String outsider,
      String policyId) {}
}
