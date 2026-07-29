package com.smartgiclaims.application.port.ledger;

public interface ClaimsLedger {
  LedgerCapabilities capabilities();

  LedgerHealth healthCheck();

  LedgerSubmission issuePolicy(IssuePolicyCommand command);

  LedgerSubmission submitObservation(ObservationCommand command);

  LedgerSubmission requestReview(ReviewRequestCommand command);

  LedgerSubmission submitReviewDecision(ReviewDecisionCommand command);

  LedgerSubmission recordSettlement(SettlementCommand command);

  GovernedPolicyState getPolicyState(LedgerPolicyRef policyRef);

  LedgerOperationStatus getOperation(LedgerOperationRef operationRef);

  ReconciliationBatch reconcileKnownOperations(OperationCursor cursor);
}
