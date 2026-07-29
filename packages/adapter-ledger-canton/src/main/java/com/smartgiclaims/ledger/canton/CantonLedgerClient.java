package com.smartgiclaims.ledger.canton;

import com.smartgiclaims.application.port.ledger.ObservationCommand;
import com.smartgiclaims.application.port.ledger.ReviewDecisionCommand;
import com.smartgiclaims.application.port.ledger.ReviewRequestCommand;
import com.smartgiclaims.application.port.ledger.SettlementCommand;
import com.smartgiclaims.domain.PolicyId;
import java.util.Optional;

interface CantonLedgerClient {
  String readVersion();

  Optional<CantonLedgerTransaction> findTransactionByCommandId(String commandId);

  Optional<CantonLedgerTransaction> findTransactionByUpdateId(String updateId);

  Optional<CantonPolicySnapshot> findPolicy(PolicyId policyId);

  CantonLedgerTransaction issuePolicy(CantonPolicyCreation creation);

  CantonLedgerTransaction submitObservation(
      CantonCommandSubmission<ObservationCommand> submission,
      String oracleParty,
      String observationCommandId);

  CantonLedgerTransaction requestReview(CantonCommandSubmission<ReviewRequestCommand> submission);

  CantonLedgerTransaction submitReviewDecision(
      CantonCommandSubmission<ReviewDecisionCommand> submission);

  CantonLedgerTransaction recordSettlement(CantonCommandSubmission<SettlementCommand> submission);

  CantonReconciliationPage reconcile(long afterOffset, int limit);
}
