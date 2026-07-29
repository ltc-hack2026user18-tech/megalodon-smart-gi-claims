package com.smartgiclaims.application;

public final class IdempotencyConflictException extends RuntimeException {
  public IdempotencyConflictException(String idempotencyKey) {
    super("idempotency key was reused with different content: " + idempotencyKey);
  }
}
