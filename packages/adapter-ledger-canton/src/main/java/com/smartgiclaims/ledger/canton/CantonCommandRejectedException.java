package com.smartgiclaims.ledger.canton;

import com.smartgiclaims.domain.ReasonCode;

final class CantonCommandRejectedException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  private final ReasonCode reasonCode;

  CantonCommandRejectedException(ReasonCode reasonCode, String message, Throwable cause) {
    super(message, cause);
    this.reasonCode = java.util.Objects.requireNonNull(reasonCode, "reasonCode must not be null");
  }

  ReasonCode reasonCode() {
    return reasonCode;
  }
}
