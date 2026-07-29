package com.smartgiclaims.application.port;

import java.util.UUID;

@FunctionalInterface
public interface IdGenerator {
  UUID nextUuid();
}
