package com.smartgiclaims.application.port.persistence;

public interface AuditEventRepository {
  void append(AuditEvent event);
}
