package com.smartgiclaims.domain;

public record ActorRef(String value) {
  public ActorRef {
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException("value must not be blank");
    }
  }
}
