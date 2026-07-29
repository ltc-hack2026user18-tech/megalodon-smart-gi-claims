package com.smartgiclaims.ledger.canton;

record CantonCommandSubmission<T>(
    T command,
    CantonPolicySnapshot policy,
    String controllerParty,
    String commandId,
    String workflowId) {
  CantonCommandSubmission {
    java.util.Objects.requireNonNull(command, "command must not be null");
    java.util.Objects.requireNonNull(policy, "policy must not be null");
    controllerParty = requireText(controllerParty, "controllerParty");
    commandId = requireText(commandId, "commandId");
    workflowId = requireText(workflowId, "workflowId");
  }

  private static String requireText(String value, String name) {
    java.util.Objects.requireNonNull(value, name + " must not be null");
    if (value.isBlank()) {
      throw new IllegalArgumentException(name + " must not be blank");
    }
    return value;
  }
}
