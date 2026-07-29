package com.smartgiclaims.api.operations;

import com.smartgiclaims.api.security.AuditAccessAuthorizer;
import com.smartgiclaims.api.security.OperationsWorkItemsAccessAuthorizer;
import com.smartgiclaims.application.integrity.GetPolicyIntegrityService;
import com.smartgiclaims.application.operations.GetOperationsMetricsService;
import com.smartgiclaims.application.operations.ListOperationsWorkItemsService;
import com.smartgiclaims.domain.PolicyId;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/operations")
class OperationsController {
  private final GetOperationsMetricsService metrics;
  private final ListOperationsWorkItemsService workItems;
  private final GetPolicyIntegrityService integrity;
  private final OperationsWorkItemsAccessAuthorizer operationsReadAccess;
  private final AuditAccessAuthorizer auditAccess;

  OperationsController(
      GetOperationsMetricsService metrics,
      ListOperationsWorkItemsService workItems,
      GetPolicyIntegrityService integrity,
      OperationsWorkItemsAccessAuthorizer operationsReadAccess,
      AuditAccessAuthorizer auditAccess) {
    this.metrics = metrics;
    this.workItems = workItems;
    this.integrity = integrity;
    this.operationsReadAccess = operationsReadAccess;
    this.auditAccess = auditAccess;
  }

  @GetMapping("/metrics")
  OperationsMetricsResponse metrics(
      @RequestHeader(value = "X-Actor-Ref", required = false) String developmentActorRef,
      Authentication authentication) {
    operationsReadAccess.authorize(authentication, developmentActorRef);
    return OperationsMetricsResponse.from(metrics.get());
  }

  @GetMapping("/work-items")
  OperationsWorkItemListResponse workItems(
      @RequestHeader(value = "X-Actor-Ref", required = false) String developmentActorRef,
      Authentication authentication,
      @RequestParam(value = "type", required = false) String type,
      @RequestParam(value = "status", required = false) String status,
      @RequestParam(value = "cursor", required = false) String cursor,
      @RequestParam(value = "limit", defaultValue = "20") int limit) {
    operationsReadAccess.authorize(authentication, developmentActorRef);
    return OperationsWorkItemListResponse.from(
        workItems.list(
            Optional.ofNullable(type),
            Optional.ofNullable(status),
            Optional.ofNullable(cursor),
            limit));
  }

  @GetMapping("/policies/{policyId}/integrity")
  PolicyIntegrityResponse policyIntegrity(
      @PathVariable UUID policyId,
      @RequestHeader(value = "X-Actor-Ref", required = false) String developmentActorRef,
      Authentication authentication) {
    auditAccess.authorize(authentication, developmentActorRef);
    return PolicyIntegrityResponse.from(integrity.get(new PolicyId(policyId)));
  }
}
