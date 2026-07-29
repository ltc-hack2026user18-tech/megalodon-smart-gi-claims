package com.smartgiclaims.application.port.payout;

@FunctionalInterface
public interface PayoutProvider {
  PayoutProviderResult initiate(PayoutInstruction instruction);
}
