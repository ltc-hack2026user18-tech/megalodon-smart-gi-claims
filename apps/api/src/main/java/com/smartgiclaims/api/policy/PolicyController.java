package com.smartgiclaims.api.policy;

import com.smartgiclaims.api.security.AuditAccessAuthorizer;
import com.smartgiclaims.api.security.AutomationAccessAuthorizer;
import com.smartgiclaims.api.security.OracleSubmissionAccessAuthorizer;
import com.smartgiclaims.api.security.PayoutAccessAuthorizer;
import com.smartgiclaims.api.security.PolicyAccessAuthorizer;
import com.smartgiclaims.api.security.RequestActorResolver;
import com.smartgiclaims.application.audit.GetPolicyAuditService;
import com.smartgiclaims.application.automation.PolicyAutomationService;
import com.smartgiclaims.application.claim.RequestReviewInput;
import com.smartgiclaims.application.claim.RequestReviewService;
import com.smartgiclaims.application.claim.ReviewDecisionResult;
import com.smartgiclaims.application.claim.ReviewRequestResult;
import com.smartgiclaims.application.claim.SubmitObservationResult;
import com.smartgiclaims.application.claim.SubmitObservationService;
import com.smartgiclaims.application.claim.SubmitReviewDecisionInput;
import com.smartgiclaims.application.claim.SubmitReviewDecisionService;
import com.smartgiclaims.application.notification.GetPolicyNotificationsService;
import com.smartgiclaims.application.payout.InitiatePayoutInput;
import com.smartgiclaims.application.payout.InitiatePayoutResult;
import com.smartgiclaims.application.payout.InitiatePayoutService;
import com.smartgiclaims.application.policy.GetPolicyStateService;
import com.smartgiclaims.application.policy.IssuePolicyResult;
import com.smartgiclaims.application.policy.IssuePolicyService;
import com.smartgiclaims.application.policy.ListPoliciesByOwnerService;
import com.smartgiclaims.application.port.ledger.IssuePolicyCommand;
import com.smartgiclaims.application.port.ledger.ObservationCommand;
import com.smartgiclaims.application.timeline.GetPolicyTimelineService;
import com.smartgiclaims.domain.ActorRef;
import com.smartgiclaims.domain.CoverWindow;
import com.smartgiclaims.domain.Money;
import com.smartgiclaims.domain.PolicyId;
import com.smartgiclaims.domain.ReviewId;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/v1/policies")
class PolicyController {
  private final IssuePolicyService issuePolicy;
  private final SubmitObservationService submitObservation;
  private final GetPolicyStateService getPolicyState;
  private final ListPoliciesByOwnerService listPoliciesByOwner;
  private final RequestReviewService requestReview;
  private final SubmitReviewDecisionService submitReviewDecision;
  private final InitiatePayoutService initiatePayout;
  private final GetPolicyTimelineService getPolicyTimeline;
  private final GetPolicyAuditService getPolicyAudit;
  private final GetPolicyNotificationsService getPolicyNotifications;
  private final RequestActorResolver actors;
  private final AuditAccessAuthorizer auditAccess;
  private final AutomationAccessAuthorizer automationAccess;
  private final OracleSubmissionAccessAuthorizer oracleSubmissionAccess;
  private final PayoutAccessAuthorizer payoutAccess;
  private final PolicyAutomationService automation;
  private final PolicyAccessAuthorizer policyAccess;
  private final ActorRef issuer;
  private final ActorRef oracle;

  PolicyController(
      IssuePolicyService issuePolicy,
      SubmitObservationService submitObservation,
      GetPolicyStateService getPolicyState,
      ListPoliciesByOwnerService listPoliciesByOwner,
      RequestReviewService requestReview,
      SubmitReviewDecisionService submitReviewDecision,
      InitiatePayoutService initiatePayout,
      GetPolicyTimelineService getPolicyTimeline,
      GetPolicyAuditService getPolicyAudit,
      GetPolicyNotificationsService getPolicyNotifications,
      RequestActorResolver actors,
      AuditAccessAuthorizer auditAccess,
      AutomationAccessAuthorizer automationAccess,
      OracleSubmissionAccessAuthorizer oracleSubmissionAccess,
      PayoutAccessAuthorizer payoutAccess,
      PolicyAutomationService automation,
      PolicyAccessAuthorizer policyAccess,
      @Value("${smartgi.ledger.issuer-ref}") String issuerRef,
      @Value("${smartgi.ledger.oracle-ref}") String oracleRef) {
    this.issuePolicy = issuePolicy;
    this.submitObservation = submitObservation;
    this.getPolicyState = getPolicyState;
    this.listPoliciesByOwner = listPoliciesByOwner;
    this.requestReview = requestReview;
    this.submitReviewDecision = submitReviewDecision;
    this.initiatePayout = initiatePayout;
    this.getPolicyTimeline = getPolicyTimeline;
    this.getPolicyAudit = getPolicyAudit;
    this.getPolicyNotifications = getPolicyNotifications;
    this.actors = actors;
    this.auditAccess = auditAccess;
    this.automationAccess = automationAccess;
    this.oracleSubmissionAccess = oracleSubmissionAccess;
    this.payoutAccess = payoutAccess;
    this.automation = automation;
    this.policyAccess = policyAccess;
    this.issuer = new ActorRef(issuerRef);
    this.oracle = new ActorRef(oracleRef);
  }

  @GetMapping
  PolicyListResponse listOwned(
      @RequestHeader(value = "X-Actor-Ref", required = false) String developmentActorRef,
      Authentication authentication,
      @RequestParam(value = "cursor", required = false) String cursor,
      @RequestParam(value = "limit", defaultValue = "20") int limit) {
    return PolicyListResponse.from(
        listPoliciesByOwner.list(
            actors.resolve(authentication, developmentActorRef),
            java.util.Optional.ofNullable(cursor),
            limit));
  }

  @PostMapping
  @ResponseStatus(HttpStatus.ACCEPTED)
  PolicyIssuanceResponse create(
      @RequestHeader("Idempotency-Key") @NotBlank String idempotencyKey,
      @RequestHeader(value = "X-Actor-Ref", required = false) String developmentActorRef,
      Authentication authentication,
      @Valid @RequestBody CreatePolicyRequest request) {
    ActorRef policyholder = actors.resolve(authentication, developmentActorRef);
    IssuePolicyResult result =
        issuePolicy.issue(
            new IssuePolicyCommand(
                new PolicyId(request.policyId()),
                issuer,
                policyholder,
                request.productVersion(),
                new CoverWindow(request.coverStartsAt(), request.coverEndsAt()),
                request.locationCommitment(),
                request.rainfallThresholdMillimetres(),
                Money.inr(request.payoutCapMinorUnits()),
                request.metadataHash(),
                idempotencyKey));
    return PolicyIssuanceResponse.from(result);
  }

  @PostMapping("/{policyId}/observations")
  @ResponseStatus(HttpStatus.ACCEPTED)
  ObservationDecisionResponse observe(
      @PathVariable UUID policyId,
      @RequestHeader("Idempotency-Key") @NotBlank String idempotencyKey,
      @RequestHeader(value = "X-Actor-Ref", required = false) String developmentActorRef,
      Authentication authentication,
      @Valid @RequestBody SubmitObservationRequest request) {
    oracleSubmissionAccess.authorize(authentication, developmentActorRef);
    SubmitObservationResult result =
        submitObservation.submit(
            new ObservationCommand(
                new PolicyId(policyId),
                oracle,
                request.eventId(),
                request.observedAt(),
                request.rainfallMillimetres(),
                request.sourceHash(),
                idempotencyKey));
    return ObservationDecisionResponse.from(result);
  }

  @GetMapping("/{policyId}")
  PolicyStateResponse state(
      @PathVariable UUID policyId,
      @RequestHeader(value = "X-Actor-Ref", required = false) String developmentActorRef,
      Authentication authentication) {
    policyAccess.authorize(new PolicyId(policyId), authentication, developmentActorRef);
    return PolicyStateResponse.from(getPolicyState.get(new PolicyId(policyId)));
  }

  @GetMapping("/{policyId}/timeline")
  PolicyTimelineResponse timeline(
      @PathVariable UUID policyId,
      @RequestHeader(value = "X-Actor-Ref", required = false) String developmentActorRef,
      Authentication authentication) {
    policyAccess.authorize(new PolicyId(policyId), authentication, developmentActorRef);
    return PolicyTimelineResponse.from(getPolicyTimeline.get(new PolicyId(policyId)));
  }

  @GetMapping("/{policyId}/audit-events")
  PolicyAuditResponse auditEvents(
      @PathVariable UUID policyId,
      @RequestHeader(value = "X-Actor-Ref", required = false) String developmentActorRef,
      Authentication authentication) {
    auditAccess.authorize(authentication, developmentActorRef);
    return PolicyAuditResponse.from(getPolicyAudit.get(new PolicyId(policyId)));
  }

  @GetMapping("/{policyId}/notifications")
  PolicyNotificationsResponse notifications(
      @PathVariable UUID policyId,
      @RequestHeader(value = "X-Actor-Ref", required = false) String developmentActorRef,
      Authentication authentication) {
    policyAccess.authorize(new PolicyId(policyId), authentication, developmentActorRef);
    return PolicyNotificationsResponse.from(getPolicyNotifications.get(new PolicyId(policyId)));
  }

  @GetMapping("/{policyId}/automation")
  PolicyAutomationResponse automation(
      @PathVariable UUID policyId,
      @RequestHeader(value = "X-Actor-Ref", required = false) String developmentActorRef,
      Authentication authentication) {
    policyAccess.authorize(new PolicyId(policyId), authentication, developmentActorRef);
    return automation
        .get(new PolicyId(policyId))
        .map(PolicyAutomationResponse::from)
        .orElseGet(() -> PolicyAutomationResponse.active(policyId));
  }

  @PostMapping("/{policyId}/automation/pause")
  PolicyAutomationResponse pauseAutomation(
      @PathVariable UUID policyId,
      @RequestHeader(value = "X-Actor-Ref", required = false) String developmentActorRef,
      Authentication authentication,
      @Valid @RequestBody ChangeAutomationRequest request) {
    automationAccess.authorize(authentication, developmentActorRef);
    return PolicyAutomationResponse.from(
        automation.pause(
            new PolicyId(policyId),
            actors.resolve(authentication, developmentActorRef),
            request.reasonHash()));
  }

  @PostMapping("/{policyId}/automation/resume")
  PolicyAutomationResponse resumeAutomation(
      @PathVariable UUID policyId,
      @RequestHeader(value = "X-Actor-Ref", required = false) String developmentActorRef,
      Authentication authentication,
      @Valid @RequestBody ChangeAutomationRequest request) {
    automationAccess.authorize(authentication, developmentActorRef);
    return PolicyAutomationResponse.from(
        automation.resume(
            new PolicyId(policyId),
            actors.resolve(authentication, developmentActorRef),
            request.reasonHash()));
  }

  @PostMapping("/{policyId}/reviews")
  @ResponseStatus(HttpStatus.ACCEPTED)
  ReviewOperationResponse requestReview(
      @PathVariable UUID policyId,
      @RequestHeader("Idempotency-Key") @NotBlank String idempotencyKey,
      @RequestHeader(value = "X-Actor-Ref", required = false) String developmentActorRef,
      Authentication authentication,
      @Valid @RequestBody RequestReviewRequest request) {
    ReviewRequestResult result =
        requestReview.request(
            new RequestReviewInput(
                new PolicyId(policyId),
                actors.resolve(authentication, developmentActorRef),
                request.reasonHash(),
                idempotencyKey));
    return ReviewOperationResponse.from(result);
  }

  @PostMapping("/{policyId}/reviews/{reviewId}/decisions")
  @ResponseStatus(HttpStatus.ACCEPTED)
  ReviewOperationResponse decideReview(
      @PathVariable UUID policyId,
      @PathVariable UUID reviewId,
      @RequestHeader("Idempotency-Key") @NotBlank String idempotencyKey,
      @RequestHeader(value = "X-Actor-Ref", required = false) String developmentActorRef,
      Authentication authentication,
      @Valid @RequestBody SubmitReviewDecisionRequest request) {
    ReviewDecisionResult result =
        submitReviewDecision.submit(
            new SubmitReviewDecisionInput(
                new PolicyId(policyId),
                new ReviewId(reviewId),
                actors.resolve(authentication, developmentActorRef),
                request.approved(),
                request.reasonHash(),
                idempotencyKey));
    return ReviewOperationResponse.from(result);
  }

  @PostMapping("/{policyId}/payouts")
  @ResponseStatus(HttpStatus.ACCEPTED)
  PayoutOperationResponse initiatePayout(
      @PathVariable UUID policyId,
      @RequestHeader("Idempotency-Key") @NotBlank String idempotencyKey,
      @RequestHeader(value = "X-Actor-Ref", required = false) String developmentActorRef,
      Authentication authentication) {
    payoutAccess.authorize(authentication, developmentActorRef);
    InitiatePayoutResult result =
        initiatePayout.initiate(
            new InitiatePayoutInput(
                new PolicyId(policyId),
                actors.resolve(authentication, developmentActorRef),
                idempotencyKey));
    return PayoutOperationResponse.from(result);
  }
}
