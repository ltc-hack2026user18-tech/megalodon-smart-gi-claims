package com.smartgiclaims.application.port.persistence;

import com.smartgiclaims.application.port.ledger.LedgerBackend;
import java.util.Optional;

public interface LedgerCheckpointRepository {
  Optional<LedgerCheckpoint> find(String consumerName, LedgerBackend backend);

  void save(LedgerCheckpoint checkpoint);
}
