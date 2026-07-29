package com.smartgiclaims.worker;

import com.smartgiclaims.application.reconciliation.LedgerReconciliationResult;
import com.smartgiclaims.application.reconciliation.LedgerReconciliationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "smartgi.reconciliation.enabled", havingValue = "true")
final class LedgerReconciliationJob {
  private static final Logger LOGGER = LoggerFactory.getLogger(LedgerReconciliationJob.class);

  private final LedgerReconciliationService reconciliation;
  private final int maximumBatches;

  LedgerReconciliationJob(
      LedgerReconciliationService reconciliation,
      @Value("${smartgi.reconciliation.maximum-batches}") int maximumBatches) {
    this.reconciliation =
        java.util.Objects.requireNonNull(reconciliation, "reconciliation must not be null");
    if (maximumBatches < 1) {
      throw new IllegalArgumentException("maximumBatches must be positive");
    }
    this.maximumBatches = maximumBatches;
  }

  @Scheduled(fixedDelayString = "${smartgi.reconciliation.interval}")
  void reconcile() {
    for (int batchNumber = 0; batchNumber < maximumBatches; batchNumber++) {
      LedgerReconciliationResult result = reconciliation.reconcileNextBatch();
      if (result.finalizedOperations() > 0 || result.unknownOperations() > 0) {
        LOGGER.info(
            "Reconciled ledger operations from cursor {} to {}: finalized={}, unknown={}",
            result.previousCursor().value(),
            result.nextCursor().value(),
            result.finalizedOperations(),
            result.unknownOperations());
      }
      if (!result.hasMore()) {
        return;
      }
    }
    LOGGER.warn("Reconciliation stopped at the configured maximum batch count");
  }
}
