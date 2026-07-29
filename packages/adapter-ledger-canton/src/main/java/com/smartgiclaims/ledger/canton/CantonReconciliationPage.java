package com.smartgiclaims.ledger.canton;

import java.util.List;

record CantonReconciliationPage(
    long nextOffset, List<CantonLedgerTransaction> transactions, boolean hasMore) {
  CantonReconciliationPage {
    if (nextOffset < 0) {
      throw new IllegalArgumentException("nextOffset must not be negative");
    }
    transactions = List.copyOf(transactions);
  }
}
