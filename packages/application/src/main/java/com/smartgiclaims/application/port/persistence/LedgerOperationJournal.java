package com.smartgiclaims.application.port.persistence;

import com.smartgiclaims.application.port.ledger.LedgerOperationRef;
import com.smartgiclaims.application.port.ledger.LedgerOperationStatus;
import com.smartgiclaims.application.port.ledger.LedgerSubmission;
import com.smartgiclaims.domain.OperationId;
import java.util.Optional;

public interface LedgerOperationJournal {
  JournalEntry prepare(PrepareLedgerOperation operation);

  JournalEntry markSubmitted(OperationId operationId, LedgerSubmission submission);

  JournalEntry markTerminal(OperationId operationId, LedgerOperationStatus status);

  default Optional<JournalEntry> findByLedgerOperationRef(LedgerOperationRef operationRef) {
    return Optional.empty();
  }
}
