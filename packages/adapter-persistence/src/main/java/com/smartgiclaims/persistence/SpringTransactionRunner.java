package com.smartgiclaims.persistence;

import com.smartgiclaims.application.port.TransactionRunner;
import java.util.Objects;
import org.springframework.transaction.support.TransactionTemplate;

public final class SpringTransactionRunner implements TransactionRunner {
  private final TransactionTemplate transactions;

  public SpringTransactionRunner(TransactionTemplate transactions) {
    this.transactions = Objects.requireNonNull(transactions, "transactions must not be null");
  }

  @Override
  public void run(Runnable work) {
    Objects.requireNonNull(work, "work must not be null");
    transactions.executeWithoutResult(status -> work.run());
  }
}
