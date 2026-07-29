package com.smartgiclaims.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SmartGiClaimsApiApplicationTest {
  @Container
  private static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer("postgres:16.9-alpine");

  @LocalServerPort private int port;

  @Autowired private TestRestTemplate restTemplate;

  @Autowired private JdbcClient jdbc;

  @Autowired private ObjectMapper objectMapper;

  @DynamicPropertySource
  static void databaseProperties(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
    registry.add("spring.datasource.username", POSTGRES::getUsername);
    registry.add("spring.datasource.password", POSTGRES::getPassword);
    registry.add("spring.flyway.enabled", () -> true);
    registry.add("smartgi.payout.mock-outcomes", () -> "FAILED,SUCCEEDED");
  }

  @Test
  void exposesLivenessAndPlatformStatus() {
    assertThat(
            restTemplate
                .getForEntity(url("/actuator/health/liveness"), String.class)
                .getStatusCode())
        .isEqualTo(HttpStatus.OK);
    assertThat(
            restTemplate
                .getForEntity(url("/actuator/health/readiness"), String.class)
                .getStatusCode())
        .isEqualTo(HttpStatus.OK);
    assertThat(restTemplate.getForEntity(url("/api/v1/platform"), String.class).getStatusCode())
        .isEqualTo(HttpStatus.OK);
    HttpHeaders oracleHeaders = new HttpHeaders();
    oracleHeaders.set("X-Actor-Ref", "claims-operator:oracle-test");
    var observation =
        restTemplate.exchange(
            url("/api/v1/oracle/observations/resolve"),
            HttpMethod.POST,
            new HttpEntity<>(
                Map.of(
                    "latitude", 12.9716,
                    "longitude", 77.5946,
                    "date", "2026-07-27"),
                oracleHeaders),
            String.class);
    assertThat(observation.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(observation.getBody())
        .contains("SIMULATOR", "\"rainfallMillimetres\":55", "sha256:")
        .doesNotContain("latitude", "longitude");
  }

  @Test
  void createsAndExactlyReplaysDeterministicQuote() {
    Map<String, Object> request =
        Map.of(
            "productVersion",
            "weather-income-shield@1",
            "locationBucket",
            "location:blr-zone-1",
            "coverStartsAt",
            Instant.parse("2026-07-27T00:00:00Z"),
            "coverEndsAt",
            Instant.parse("2026-08-04T00:00:00Z"),
            "benefitMinorUnits",
            1_000_000);
    HttpHeaders headers = actorHeaders("quote-http-1", "customer:quote-001");
    HttpEntity<Map<String, Object>> entity = new HttpEntity<>(request, headers);

    var first = restTemplate.exchange(url("/api/v1/quotes"), HttpMethod.POST, entity, String.class);
    var replay =
        restTemplate.exchange(url("/api/v1/quotes"), HttpMethod.POST, entity, String.class);

    assertThat(first.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(replay.getBody()).isEqualTo(first.getBody());
    assertThat(first.getBody())
        .contains(
            "\"weeklyRateBasisPoints\":350",
            "\"coverageBlocks\":2",
            "\"basePremiumMinorUnits\":70000",
            "\"taxMinorUnits\":12600",
            "\"totalPremiumMinorUnits\":82600");
    Map<String, Object> changed = new HashMap<>(request);
    changed.put("locationBucket", "location:coastal-high");
    var conflict =
        restTemplate.exchange(
            url("/api/v1/quotes"),
            HttpMethod.POST,
            new HttpEntity<>(changed, headers),
            String.class);
    assertThat(conflict.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    assertThat(
            jdbc.sql("SELECT COUNT(*) FROM quotes WHERE idempotency_key = 'quote-http-1'")
                .query(Integer.class)
                .single())
        .isEqualTo(1);

    Map<String, Object> floodRequest = new HashMap<>(request);
    floodRequest.put("productVersion", "home-flood-event-cover@1");
    floodRequest.put("locationBucket", "location:coastal-high");
    var floodQuote =
        restTemplate.exchange(
            url("/api/v1/quotes"),
            HttpMethod.POST,
            new HttpEntity<>(floodRequest, actorHeaders("quote-http-flood", "customer:quote-001")),
            String.class);
    assertThat(floodQuote.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(floodQuote.getBody())
        .contains(
            "\"productDisplayName\":\"Home Flood Event Cover\"",
            "\"triggerThreshold\":80",
            "\"weeklyRateBasisPoints\":700");
    assertThat(
            jdbc.sql(
                    "SELECT trigger_threshold FROM quotes WHERE idempotency_key = 'quote-http-flood'")
                .query(Integer.class)
                .single())
        .isEqualTo(80);
  }

  @Test
  void listsActiveCustomerSafeProductDefinitions() throws Exception {
    var products =
        restTemplate.exchange(
            url("/api/v1/products"), HttpMethod.GET, HttpEntity.EMPTY, String.class);

    assertThat(products.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(products.getBody())
        .contains(
            "weather-income-shield@1",
            "weather-income-shield-enhanced@1",
            "weather-income-shield-comprehensive@1",
            "home-flood-event-cover@1",
            "RAINFALL_AT_OR_ABOVE",
            "location:blr-zone-1",
            "property damage is not assessed")
        .doesNotContain("locationWeeklyRateBasisPoints");
    assertThat(objectMapper.readTree(products.getBody())).hasSize(4);
  }

  @Test
  void completesSyntheticOnboardingFromOwnedUnexpiredQuote() throws Exception {
    HttpHeaders quoteHeaders = actorHeaders("quote-onboarding-http", "customer:onboarding-http");
    Map<String, Object> quoteRequest =
        Map.of(
            "productVersion",
            "weather-income-shield@1",
            "locationBucket",
            "location:blr-zone-1",
            "coverStartsAt",
            Instant.now().plusSeconds(3_600),
            "coverEndsAt",
            Instant.now().plusSeconds(608_400),
            "benefitMinorUnits",
            1_000_000);
    var quote =
        restTemplate.exchange(
            url("/api/v1/quotes"),
            HttpMethod.POST,
            new HttpEntity<>(quoteRequest, quoteHeaders),
            String.class);
    String quoteId = objectMapper.readTree(quote.getBody()).get("quoteId").asText();
    Map<String, Object> onboardingRequest =
        Map.of(
            "quoteId",
            quoteId,
            "consentVersion",
            "weather-cover-consent@1",
            "consentHash",
            "sha256:synthetic-consent",
            "payoutInstrumentTokenHash",
            "sha256:synthetic-upi-token");
    HttpEntity<Map<String, Object>> onboardingEntity =
        new HttpEntity<>(
            onboardingRequest, actorHeaders("onboarding-http-1", "customer:onboarding-http"));

    var first =
        restTemplate.exchange(
            url("/api/v1/onboarding"), HttpMethod.POST, onboardingEntity, String.class);
    var replay =
        restTemplate.exchange(
            url("/api/v1/onboarding"), HttpMethod.POST, onboardingEntity, String.class);
    String onboardingId = objectMapper.readTree(first.getBody()).get("onboardingId").asText();
    UUID policyId = UUID.fromString("0190f1d0-8e30-7000-8000-000000000006");
    var purchase =
        restTemplate.exchange(
            url("/api/v1/purchases"),
            HttpMethod.POST,
            new HttpEntity<>(
                Map.of("onboardingId", onboardingId, "policyId", policyId),
                actorHeaders("purchase-http-1", "customer:onboarding-http")),
            String.class);
    var thresholdOverride =
        restTemplate.exchange(
            url("/api/v1/purchases"),
            HttpMethod.POST,
            new HttpEntity<>(
                Map.of(
                    "onboardingId",
                    onboardingId,
                    "policyId",
                    UUID.fromString("0190f1d0-8e30-7000-8000-000000000016"),
                    "rainfallThresholdMillimetres",
                    1),
                actorHeaders("purchase-http-threshold-override", "customer:onboarding-http")),
            String.class);
    UUID reusedPolicyId = UUID.fromString("0190f1d0-8e30-7000-8000-000000000026");
    var reusedOnboarding =
        restTemplate.exchange(
            url("/api/v1/purchases"),
            HttpMethod.POST,
            new HttpEntity<>(
                Map.of("onboardingId", onboardingId, "policyId", reusedPolicyId),
                actorHeaders("purchase-http-reused-onboarding", "customer:onboarding-http")),
            String.class);
    HttpHeaders documentHeaders = new HttpHeaders();
    documentHeaders.set("X-Actor-Ref", "customer:onboarding-http");
    var document =
        restTemplate.exchange(
            url("/api/v1/policies/" + policyId + "/document"),
            HttpMethod.GET,
            new HttpEntity<>(documentHeaders),
            byte[].class);
    HttpHeaders auditHeaders = new HttpHeaders();
    auditHeaders.set("X-Actor-Ref", "security-auditor:onboarding-integrity");
    var integrity =
        restTemplate.exchange(
            url("/api/v1/operations/policies/" + policyId + "/integrity"),
            HttpMethod.GET,
            new HttpEntity<>(auditHeaders),
            String.class);
    var deniedIntegrity =
        restTemplate.exchange(
            url("/api/v1/operations/policies/" + policyId + "/integrity"),
            HttpMethod.GET,
            new HttpEntity<>(actorHeaders("unused", "customer:onboarding-http")),
            String.class);

    assertThat(first.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(replay.getBody()).isEqualTo(first.getBody());
    assertThat(first.getBody())
        .contains(
            "\"kycStatus\":\"PASSED\"",
            "\"premiumStatus\":\"SUCCEEDED\"",
            "\"premiumMinorUnits\":41300",
            "\"state\":\"READY_FOR_POLICY_ISSUANCE\"")
        .doesNotContain("synthetic-upi-token", "synthetic-consent");
    assertThat(purchase.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
    assertThat(thresholdOverride.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(reusedOnboarding.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    assertThat(
            jdbc.sql("SELECT COUNT(*) FROM ledger_operations WHERE policy_id = :policyId")
                .param("policyId", reusedPolicyId)
                .query(Integer.class)
                .single())
        .isZero();
    assertThat(purchase.getBody()).contains(policyId.toString(), "FINALIZED");
    assertThat(document.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(document.getHeaders().getContentType())
        .isEqualTo(org.springframework.http.MediaType.APPLICATION_PDF);
    assertThat(new String(document.getBody(), 0, 5, java.nio.charset.StandardCharsets.US_ASCII))
        .startsWith("%PDF-");
    String documentHash = document.getHeaders().getFirst("X-Document-SHA256");
    assertThat(documentHash).startsWith("sha256:");
    assertThat(integrity.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(integrity.getBody())
        .contains(
            "\"issuingBackend\":\"MOCK\"",
            "\"productVersion\":\"weather-income-shield@1\"",
            "\"ruleVersion\":\"rainfall-at-or-above@1\"",
            "\"coverStartsAt\"",
            "\"coverEndsAt\"",
            "\"documentDigestVerified\":true",
            "\"ledgerBindingImmutable\":true",
            "\"onLedgerFields\"",
            "\"offLedgerFields\"")
        .doesNotContain(
            "ledgerPolicyRef",
            "ledgerOperationRef",
            "policyholderRef",
            "payoutInstrumentTokenHash",
            "providerReference");
    assertThat(deniedIntegrity.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(
            jdbc.sql(
                    "SELECT COUNT(*) FROM ledger_operations WHERE policy_id = :policyId AND request_hash IS NOT NULL")
                .param("policyId", policyId)
                .query(Integer.class)
                .single())
        .isEqualTo(1);
    assertThat(
            jdbc.sql("SELECT sha256 FROM policy_documents WHERE policy_id = :policyId")
                .param("policyId", policyId)
                .query(String.class)
                .single())
        .isEqualTo(documentHash);
    assertThat(
            jdbc.sql("SELECT COUNT(*) FROM policy_ledger_bindings WHERE policy_id = :policyId")
                .param("policyId", policyId)
                .query(Integer.class)
                .single())
        .isEqualTo(1);
    assertThat(
            jdbc.sql(
                    "SELECT COUNT(*) FROM onboarding_sessions WHERE idempotency_key = 'onboarding-http-1'")
                .query(Integer.class)
                .single())
        .isEqualTo(1);
  }

  @Test
  void issuesAndReplaysOnePolicyThroughTheHttpContract() {
    UUID policyId = UUID.fromString("0190f1d0-8e30-7000-8000-000000000001");
    Map<String, Object> request =
        Map.of(
            "policyId",
            policyId,
            "productVersion",
            "weather-income-shield@1",
            "coverStartsAt",
            Instant.parse("2026-07-26T00:00:00Z"),
            "coverEndsAt",
            Instant.parse("2026-08-02T00:00:00Z"),
            "locationCommitment",
            "location:blr-zone-1",
            "rainfallThresholdMillimetres",
            50,
            "payoutCapMinorUnits",
            100_000,
            "metadataHash",
            "sha256:policy-metadata");
    HttpHeaders headers = new HttpHeaders();
    headers.set("Idempotency-Key", "issue-policy-http-1");
    headers.set("X-Actor-Ref", "customer:synthetic-001");
    HttpEntity<Map<String, Object>> entity = new HttpEntity<>(request, headers);

    var first =
        restTemplate.exchange(url("/api/v1/policies"), HttpMethod.POST, entity, String.class);
    var replay =
        restTemplate.exchange(url("/api/v1/policies"), HttpMethod.POST, entity, String.class);

    assertThat(first.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
    assertThat(replay.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
    assertThat(replay.getBody()).isEqualTo(first.getBody());
    assertThat(first.getBody()).contains("FINALIZED", policyId.toString(), "mock:policy:");

    Map<String, Object> changedRequest = new HashMap<>(request);
    changedRequest.put("metadataHash", "sha256:changed");
    var conflict =
        restTemplate.exchange(
            url("/api/v1/policies"),
            HttpMethod.POST,
            new HttpEntity<>(changedRequest, headers),
            String.class);
    assertThat(conflict.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    assertThat(conflict.getBody()).contains("IDEMPOTENCY_CONFLICT");
    assertThat(
            jdbc.sql("SELECT COUNT(*) FROM ledger_operations WHERE policy_id = :policyId")
                .param("policyId", policyId)
                .query(Integer.class)
                .single())
        .isEqualTo(1);
    assertThat(
            jdbc.sql("SELECT COUNT(*) FROM policy_ledger_bindings WHERE policy_id = :policyId")
                .param("policyId", policyId)
                .query(Integer.class)
                .single())
        .isEqualTo(1);
  }

  @Test
  void evaluatesAWeatherObservationAndRejectsTheDuplicateEvent() {
    UUID policyId = UUID.fromString("0190f1d0-8e30-7000-8000-000000000002");
    Map<String, Object> policyRequest = policyRequest(policyId, "sha256:policy-metadata-2");
    HttpHeaders policyHeaders = new HttpHeaders();
    policyHeaders.set("Idempotency-Key", "issue-policy-http-2");
    policyHeaders.set("X-Actor-Ref", "customer:synthetic-001");
    assertThat(
            restTemplate
                .exchange(
                    url("/api/v1/policies"),
                    HttpMethod.POST,
                    new HttpEntity<>(policyRequest, policyHeaders),
                    String.class)
                .getStatusCode())
        .isEqualTo(HttpStatus.ACCEPTED);

    Map<String, Object> observation =
        Map.of(
            "eventId", "weather-event-2",
            "observedAt", "2026-07-27T00:00:00Z",
            "rainfallMillimetres", 55,
            "sourceHash", "sha256:weather-event-2");
    HttpHeaders anonymousHeaders = new HttpHeaders();
    anonymousHeaders.set("Idempotency-Key", "observe-policy-http-2-anonymous");
    var anonymous =
        restTemplate.exchange(
            url("/api/v1/policies/" + policyId + "/observations"),
            HttpMethod.POST,
            new HttpEntity<>(observation, anonymousHeaders),
            String.class);
    assertThat(anonymous.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

    HttpHeaders unauthorizedHeaders =
        actorHeaders("observe-policy-http-2-unauthorized", "customer:synthetic-001");
    var unauthorized =
        restTemplate.exchange(
            url("/api/v1/policies/" + policyId + "/observations"),
            HttpMethod.POST,
            new HttpEntity<>(observation, unauthorizedHeaders),
            String.class);
    assertThat(unauthorized.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(
            jdbc.sql("SELECT COUNT(*) FROM ledger_operations WHERE policy_id = :policyId")
                .param("policyId", policyId)
                .query(Integer.class)
                .single())
        .isEqualTo(1);

    HttpHeaders observationHeaders =
        actorHeaders("observe-policy-http-2", "claims-operator:oracle-test");
    HttpEntity<Map<String, Object>> observationEntity =
        new HttpEntity<>(observation, observationHeaders);

    var decision =
        restTemplate.exchange(
            url("/api/v1/policies/" + policyId + "/observations"),
            HttpMethod.POST,
            observationEntity,
            String.class);
    var replay =
        restTemplate.exchange(
            url("/api/v1/policies/" + policyId + "/observations"),
            HttpMethod.POST,
            observationEntity,
            String.class);
    var state = getPolicyResource(policyId, "", "customer:synthetic-001");
    var otherCustomerState = getPolicyResource(policyId, "", "customer:other");

    assertThat(decision.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
    assertThat(decision.getBody()).contains("FINALIZED", "THRESHOLD_MET");
    assertThat(replay.getBody()).isEqualTo(decision.getBody());
    assertThat(state.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(state.getBody()).contains("CLAIM_IN_PROGRESS", "CLAIM_AUTHORIZED");
    assertThat(otherCustomerState.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

    HttpHeaders duplicateHeaders =
        actorHeaders("observe-policy-http-2-duplicate", "claims-operator:oracle-test");
    var duplicate =
        restTemplate.exchange(
            url("/api/v1/policies/" + policyId + "/observations"),
            HttpMethod.POST,
            new HttpEntity<>(observation, duplicateHeaders),
            String.class);
    assertThat(duplicate.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
    assertThat(duplicate.getBody()).contains("REJECTED", "DUPLICATE_EVENT");
    assertThat(
            jdbc.sql("SELECT COUNT(*) FROM ledger_operations WHERE policy_id = :policyId")
                .param("policyId", policyId)
                .query(Integer.class)
                .single())
        .isEqualTo(3);
  }

  @Test
  void requiresTwoDistinctReviewersForAnEligibleDeniedClaim() throws Exception {
    UUID policyId = UUID.fromString("0190f1d0-8e30-7000-8000-000000000003");
    HttpHeaders issueHeaders = actorHeaders("issue-policy-http-3", "customer:synthetic-003");
    assertThat(
            restTemplate
                .exchange(
                    url("/api/v1/policies"),
                    HttpMethod.POST,
                    new HttpEntity<>(
                        policyRequest(policyId, "sha256:policy-metadata-3"), issueHeaders),
                    String.class)
                .getStatusCode())
        .isEqualTo(HttpStatus.ACCEPTED);

    HttpHeaders observationHeaders =
        actorHeaders("observe-policy-http-3-denied", "claims-operator:oracle-test");
    Map<String, Object> deniedObservation =
        Map.of(
            "eventId", "weather-event-3",
            "observedAt", "2026-07-27T00:00:00Z",
            "rainfallMillimetres", 20,
            "sourceHash", "sha256:weather-event-3");
    var denial =
        restTemplate.exchange(
            url("/api/v1/policies/" + policyId + "/observations"),
            HttpMethod.POST,
            new HttpEntity<>(deniedObservation, observationHeaders),
            String.class);
    assertThat(denial.getBody()).contains("THRESHOLD_NOT_MET");

    HttpHeaders reviewHeaders = actorHeaders("review-policy-http-3", "customer:synthetic-003");
    var review =
        restTemplate.exchange(
            url("/api/v1/policies/" + policyId + "/reviews"),
            HttpMethod.POST,
            new HttpEntity<>(Map.of("reasonHash", "sha256:review-request-3"), reviewHeaders),
            String.class);
    assertThat(review.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
    assertThat(review.getBody()).contains("MANUAL_REVIEW_REQUIRED");
    String reviewId = objectMapper.readTree(review.getBody()).get("reviewId").asText();

    HttpHeaders operatorHeaders = new HttpHeaders();
    operatorHeaders.set("X-Actor-Ref", "claims-operator:review-discovery");
    var openReviewWork =
        restTemplate.exchange(
            url("/api/v1/operations/work-items?type=REVIEW"),
            HttpMethod.GET,
            new HttpEntity<>(operatorHeaders),
            String.class);
    assertThat(openReviewWork.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(openReviewWork.getBody())
        .contains(policyId.toString(), "\"reviewId\":\"" + reviewId + "\"");

    Map<String, Object> approval = Map.of("approved", true, "reasonHash", "sha256:approved");
    var maker =
        submitReviewDecision(policyId, reviewId, approval, "review-maker-http-3", "reviewer:maker");
    var duplicateMaker =
        submitReviewDecision(
            policyId, reviewId, approval, "review-maker-http-3-duplicate", "reviewer:maker");
    var checker =
        submitReviewDecision(
            policyId, reviewId, approval, "review-checker-http-3", "reviewer:checker");
    var state = getPolicyResource(policyId, "", "customer:synthetic-003");

    assertThat(maker.getBody()).contains("FINALIZED", "REVIEW_APPROVAL_RECORDED");
    assertThat(duplicateMaker.getBody()).contains("REJECTED", "REVIEWER_ALREADY_VOTED");
    assertThat(checker.getBody()).contains("FINALIZED", "REVIEW_APPROVED");
    assertThat(state.getBody()).contains("CLAIM_IN_PROGRESS", "REVIEW_APPROVED");
    assertThat(
            jdbc.sql("SELECT COUNT(*) FROM ledger_operations WHERE policy_id = :policyId")
                .param("policyId", policyId)
                .query(Integer.class)
                .single())
        .isEqualTo(6);
    assertThat(
            jdbc.sql("SELECT COUNT(*) FROM audit_events WHERE entity_id = :policyId")
                .param("policyId", policyId)
                .query(Integer.class)
                .single())
        .isEqualTo(6);
    assertThat(
            jdbc.sql(
                    "SELECT COUNT(*) FROM audit_events WHERE entity_id = :policyId AND actor_type = 'reviewer'")
                .param("policyId", policyId)
                .query(Integer.class)
                .single())
        .isEqualTo(3);
  }

  @Test
  void retriesAFailedPayoutAndReplaysTheSettledResult() throws Exception {
    UUID policyId = UUID.fromString("0190f1d0-8e30-7000-8000-000000000004");
    assertThat(
            restTemplate
                .exchange(
                    url("/api/v1/policies"),
                    HttpMethod.POST,
                    new HttpEntity<>(
                        policyRequest(policyId, "sha256:policy-metadata-4"),
                        actorHeaders("issue-policy-http-4", "customer:synthetic-004")),
                    String.class)
                .getStatusCode())
        .isEqualTo(HttpStatus.ACCEPTED);

    Map<String, Object> observation =
        Map.of(
            "eventId", "weather-event-4",
            "observedAt", "2026-07-27T00:00:00Z",
            "rainfallMillimetres", 55,
            "sourceHash", "sha256:weather-event-4");
    HttpHeaders observationHeaders =
        actorHeaders("observe-policy-http-4", "claims-operator:oracle-test");
    assertThat(
            restTemplate
                .exchange(
                    url("/api/v1/policies/" + policyId + "/observations"),
                    HttpMethod.POST,
                    new HttpEntity<>(observation, observationHeaders),
                    String.class)
                .getStatusCode())
        .isEqualTo(HttpStatus.ACCEPTED);

    var unauthorizedPayout =
        restTemplate.exchange(
            url("/api/v1/policies/" + policyId + "/payouts"),
            HttpMethod.POST,
            new HttpEntity<>(
                actorHeaders("payout-policy-http-4-unauthorized", "customer:synthetic-004")),
            String.class);
    assertThat(unauthorizedPayout.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

    var reviewerPayout =
        restTemplate.exchange(
            url("/api/v1/policies/" + policyId + "/payouts"),
            HttpMethod.POST,
            new HttpEntity<>(
                actorHeaders("payout-policy-http-4-reviewer", "reviewer:synthetic-reviewer")),
            String.class);
    assertThat(reviewerPayout.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(
            jdbc.sql("SELECT COUNT(*) FROM payout_attempts WHERE policy_id = :policyId")
                .param("policyId", policyId)
                .query(Integer.class)
                .single())
        .isZero();

    var failure = initiatePayout(policyId, "payout-policy-http-4-fail");
    var failureReplay = initiatePayout(policyId, "payout-policy-http-4-fail");
    var success = initiatePayout(policyId, "payout-policy-http-4-retry");
    var successReplay = initiatePayout(policyId, "payout-policy-http-4-retry");
    var state = getPolicyResource(policyId, "", "customer:synthetic-004");
    var timeline = getPolicyResource(policyId, "/timeline", "customer:synthetic-004");
    var notifications = getPolicyResource(policyId, "/notifications", "customer:synthetic-004");
    HttpHeaders auditHeaders = new HttpHeaders();
    auditHeaders.set("X-Actor-Ref", "security-auditor:synthetic-auditor");
    var audit =
        restTemplate.exchange(
            url("/api/v1/policies/" + policyId + "/audit-events"),
            HttpMethod.GET,
            new HttpEntity<>(auditHeaders),
            String.class);
    var deniedAudit =
        restTemplate.exchange(
            url("/api/v1/policies/" + policyId + "/audit-events"),
            HttpMethod.GET,
            new HttpEntity<>(actorHeaders("unused", "customer:synthetic-004")),
            String.class);
    HttpHeaders operationsHeaders = new HttpHeaders();
    operationsHeaders.set("X-Actor-Ref", "claims-operator:metrics-test");
    var metrics =
        restTemplate.exchange(
            url("/api/v1/operations/metrics"),
            HttpMethod.GET,
            new HttpEntity<>(operationsHeaders),
            String.class);

    assertThat(failure.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
    assertThat(failure.getBody()).contains("FAILED", "FINALIZED", "PAYOUT_FAILED");
    assertThat(failureReplay.getBody()).isEqualTo(failure.getBody());
    assertThat(success.getBody()).contains("SUCCEEDED", "FINALIZED", "CLAIM_SETTLED");
    assertThat(successReplay.getBody()).isEqualTo(success.getBody());
    assertThat(state.getBody()).contains("CLAIMED", "CLAIM_SETTLED");
    assertThat(timeline.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(objectMapper.readTree(timeline.getBody()).get("entries").findValuesAsText("action"))
        .containsExactly(
            "ISSUE_POLICY",
            "SUBMIT_OBSERVATION",
            "INITIATE_PAYOUT",
            "RECORD_SETTLEMENT",
            "INITIATE_PAYOUT",
            "RECORD_SETTLEMENT");
    assertThat(notifications.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(notifications.getBody())
        .contains(
            "\"channels\":[\"SMS\",\"WHATSAPP\"]",
            "SIMULATED_DELIVERED",
            "Your Weather Income Shield cover is active.",
            "The weather trigger was met. Your claim is approved.",
            "The payment attempt failed. Your approved claim remains open.",
            "Your claim is settled.")
        .doesNotContain("sha256:", "mock:operation:", "ledgerOperationRef");
    assertThat(audit.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(objectMapper.readTree(audit.getBody()).get("events").findValuesAsText("action"))
        .containsExactly(
            "ISSUE_POLICY", "SUBMIT_OBSERVATION", "RECORD_SETTLEMENT", "RECORD_SETTLEMENT");
    assertThat(audit.getBody()).contains("payout", "operator", "requestHash", "ledgerOperationRef");
    assertThat(deniedAudit.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(metrics.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(metrics.getBody())
        .contains(
            "\"policies\":",
            "\"finalizedOperations\":",
            "\"authorizedClaims\":",
            "\"payoutAttempts\":",
            "\"successfulPayouts\":",
            "\"failedPayouts\":",
            "\"observationToDecisionAverageMilliseconds\":",
            "\"decisionToSettlementAverageMilliseconds\":",
            "\"uniqueObservationClaims\":",
            "\"straightThroughEligibleClaims\":",
            "\"straightThroughRateBasisPoints\":");
    assertThat(
            jdbc.sql("SELECT COUNT(*) FROM payout_attempts WHERE policy_id = :policyId")
                .param("policyId", policyId)
                .query(Integer.class)
                .single())
        .isEqualTo(2);
    assertThat(
            jdbc.sql("SELECT COUNT(*) FROM audit_events WHERE entity_id = :policyId")
                .param("policyId", policyId)
                .query(Integer.class)
                .single())
        .isEqualTo(4);
    assertThat(
            jdbc.sql(
                    "SELECT COUNT(*) FROM ledger_operations WHERE policy_id = :policyId AND operation_type = 'record_settlement'")
                .param("policyId", policyId)
                .query(Integer.class)
                .single())
        .isEqualTo(2);
  }

  @Test
  void pausesAndResumesAutomaticClaimEvaluationWithPrivilegedAudit() throws Exception {
    UUID policyId = UUID.fromString("0190f1d0-8e30-7000-8000-000000000005");
    assertThat(
            restTemplate
                .exchange(
                    url("/api/v1/policies"),
                    HttpMethod.POST,
                    new HttpEntity<>(
                        policyRequest(policyId, "sha256:policy-metadata-5"),
                        actorHeaders("issue-policy-http-5", "customer:synthetic-005")),
                    String.class)
                .getStatusCode())
        .isEqualTo(HttpStatus.ACCEPTED);
    Map<String, Object> control = Map.of("reasonHash", "sha256:catastrophe-operations-hold");
    var forbidden =
        restTemplate.exchange(
            url("/api/v1/policies/" + policyId + "/automation/pause"),
            HttpMethod.POST,
            new HttpEntity<>(control, actorHeaders("unused", "customer:synthetic-005")),
            String.class);
    HttpHeaders operatorHeaders = new HttpHeaders();
    operatorHeaders.set("X-Actor-Ref", "claims-operator:synthetic-ops");
    var paused =
        restTemplate.exchange(
            url("/api/v1/policies/" + policyId + "/automation/pause"),
            HttpMethod.POST,
            new HttpEntity<>(control, operatorHeaders),
            String.class);
    Map<String, Object> observation =
        Map.of(
            "eventId",
            "weather-event-paused-5",
            "observedAt",
            "2026-07-27T00:00:00Z",
            "rainfallMillimetres",
            55,
            "sourceHash",
            "sha256:weather-event-paused-5");
    HttpHeaders observationHeaders =
        actorHeaders("observe-paused-http-5", "claims-operator:synthetic-ops");
    var blockedObservation =
        restTemplate.exchange(
            url("/api/v1/policies/" + policyId + "/observations"),
            HttpMethod.POST,
            new HttpEntity<>(observation, observationHeaders),
            String.class);
    var resumed =
        restTemplate.exchange(
            url("/api/v1/policies/" + policyId + "/automation/resume"),
            HttpMethod.POST,
            new HttpEntity<>(Map.of("reasonHash", "sha256:operations-resumed"), operatorHeaders),
            String.class);
    var acceptedObservation =
        restTemplate.exchange(
            url("/api/v1/policies/" + policyId + "/observations"),
            HttpMethod.POST,
            new HttpEntity<>(observation, observationHeaders),
            String.class);
    HttpHeaders auditHeaders = new HttpHeaders();
    auditHeaders.set("X-Actor-Ref", "security-auditor:automation-test");
    var audit =
        restTemplate.exchange(
            url("/api/v1/policies/" + policyId + "/audit-events"),
            HttpMethod.GET,
            new HttpEntity<>(auditHeaders),
            String.class);

    assertThat(forbidden.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(paused.getBody()).contains("\"paused\":true", "claims-operator:synthetic-ops");
    assertThat(blockedObservation.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    assertThat(
            jdbc.sql(
                    "SELECT COUNT(*) FROM ledger_operations WHERE policy_id = :policyId AND operation_type = 'submit_observation'")
                .param("policyId", policyId)
                .query(Integer.class)
                .single())
        .isEqualTo(1);
    assertThat(resumed.getBody()).contains("\"paused\":false");
    assertThat(acceptedObservation.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
    assertThat(audit.getBody()).contains("PAUSE_AUTOMATION", "RESUME_AUTOMATION");
  }

  private org.springframework.http.ResponseEntity<String> submitReviewDecision(
      UUID policyId,
      String reviewId,
      Map<String, Object> request,
      String idempotencyKey,
      String actorRef) {
    return restTemplate.exchange(
        url("/api/v1/policies/" + policyId + "/reviews/" + reviewId + "/decisions"),
        HttpMethod.POST,
        new HttpEntity<>(request, actorHeaders(idempotencyKey, actorRef)),
        String.class);
  }

  private org.springframework.http.ResponseEntity<String> initiatePayout(
      UUID policyId, String idempotencyKey) {
    return restTemplate.exchange(
        url("/api/v1/policies/" + policyId + "/payouts"),
        HttpMethod.POST,
        new HttpEntity<>(actorHeaders(idempotencyKey, "payout:operator")),
        String.class);
  }

  private org.springframework.http.ResponseEntity<String> getPolicyResource(
      UUID policyId, String suffix, String actorRef) {
    HttpHeaders headers = new HttpHeaders();
    headers.set("X-Actor-Ref", actorRef);
    return restTemplate.exchange(
        url("/api/v1/policies/" + policyId + suffix),
        HttpMethod.GET,
        new HttpEntity<>(headers),
        String.class);
  }

  private static HttpHeaders actorHeaders(String idempotencyKey, String actorRef) {
    HttpHeaders headers = new HttpHeaders();
    headers.set("Idempotency-Key", idempotencyKey);
    headers.set("X-Actor-Ref", actorRef);
    return headers;
  }

  private static Map<String, Object> policyRequest(UUID policyId, String metadataHash) {
    return Map.of(
        "policyId",
        policyId,
        "productVersion",
        "weather-income-shield@1",
        "coverStartsAt",
        Instant.parse("2026-07-26T00:00:00Z"),
        "coverEndsAt",
        Instant.parse("2026-08-02T00:00:00Z"),
        "locationCommitment",
        "location:blr-zone-1",
        "rainfallThresholdMillimetres",
        50,
        "payoutCapMinorUnits",
        100_000,
        "metadataHash",
        metadataHash);
  }

  @Test
  void listsOwnedPoliciesAndPrivilegedWorkItems() throws Exception {
    UUID owned = UUID.fromString("0190f1d0-8e30-7000-8000-000000000501");
    UUID other = UUID.fromString("0190f1d0-8e30-7000-8000-000000000502");
    assertThat(
            restTemplate
                .exchange(
                    url("/api/v1/policies"),
                    HttpMethod.POST,
                    new HttpEntity<>(
                        policyRequest(owned, "sha256:discover-owned"),
                        actorHeaders("discover-owned", "customer:synthetic-501")),
                    String.class)
                .getStatusCode())
        .isEqualTo(HttpStatus.ACCEPTED);
    assertThat(
            restTemplate
                .exchange(
                    url("/api/v1/policies"),
                    HttpMethod.POST,
                    new HttpEntity<>(
                        policyRequest(other, "sha256:discover-other"),
                        actorHeaders("discover-other", "customer:synthetic-502")),
                    String.class)
                .getStatusCode())
        .isEqualTo(HttpStatus.ACCEPTED);

    HttpHeaders ownerHeaders = new HttpHeaders();
    ownerHeaders.set("X-Actor-Ref", "customer:synthetic-501");
    var ownedList =
        restTemplate.exchange(
            url("/api/v1/policies?limit=20"),
            HttpMethod.GET,
            new HttpEntity<>(ownerHeaders),
            String.class);
    assertThat(ownedList.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(ownedList.getBody()).contains(owned.toString()).doesNotContain(other.toString());

    HttpHeaders customerDenied = new HttpHeaders();
    customerDenied.set("X-Actor-Ref", "customer:synthetic-501");
    var deniedWork =
        restTemplate.exchange(
            url("/api/v1/operations/work-items"),
            HttpMethod.GET,
            new HttpEntity<>(customerDenied),
            String.class);
    assertThat(deniedWork.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

    HttpHeaders operatorHeaders = new HttpHeaders();
    operatorHeaders.set("X-Actor-Ref", "claims-operator:discover");
    var workItems =
        restTemplate.exchange(
            url("/api/v1/operations/work-items?limit=20"),
            HttpMethod.GET,
            new HttpEntity<>(operatorHeaders),
            String.class);
    assertThat(workItems.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(objectMapper.readTree(workItems.getBody()).get("items").isArray()).isTrue();
  }

  private String url(String path) {
    return "http://localhost:" + port + path;
  }
}
