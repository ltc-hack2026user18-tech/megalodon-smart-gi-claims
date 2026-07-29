package com.smartgiclaims.ledger.canton;

import com.smartgiclaims.application.port.ledger.IssuePolicyCommand;
import java.util.List;

record CantonPolicyCreation(
    IssuePolicyCommand command,
    String issuerParty,
    String policyholderParty,
    String oracleParty,
    List<String> reviewerParties,
    String payoutOperatorParty,
    String commandId,
    String workflowId) {
  CantonPolicyCreation {
    java.util.Objects.requireNonNull(command, "command must not be null");
    issuerParty = requireText(issuerParty, "issuerParty");
    policyholderParty = requireText(policyholderParty, "policyholderParty");
    oracleParty = requireText(oracleParty, "oracleParty");
    reviewerParties = List.copyOf(reviewerParties);
    if (reviewerParties.size() < 2) {
      throw new IllegalArgumentException("at least two reviewer parties are required");
    }
    payoutOperatorParty = requireText(payoutOperatorParty, "payoutOperatorParty");
    commandId = requireText(commandId, "commandId");
    workflowId = requireText(workflowId, "workflowId");
  }

  private static String requireText(String value, String name) {
    java.util.Objects.requireNonNull(value, name + " must not be null");
    if (value.isBlank()) {
      throw new IllegalArgumentException(name + " must not be blank");
    }
    return value;
  }
}
