package com.smartgiclaims.application.port;

@FunctionalInterface
public interface TransactionRunner {
  void run(Runnable work);
}
