package com.smartgiclaims.api.policy;

import com.smartgiclaims.api.security.PolicyAccessAuthorizer;
import com.smartgiclaims.application.document.GetPolicyDocumentService;
import com.smartgiclaims.domain.PolicyId;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/policies")
class PolicyDocumentController {
  private final GetPolicyDocumentService documents;
  private final PolicyAccessAuthorizer access;

  PolicyDocumentController(GetPolicyDocumentService documents, PolicyAccessAuthorizer access) {
    this.documents = documents;
    this.access = access;
  }

  @GetMapping(value = "/{policyId}/document", produces = MediaType.APPLICATION_PDF_VALUE)
  ResponseEntity<byte[]> download(
      @PathVariable UUID policyId,
      @RequestHeader(value = "X-Actor-Ref", required = false) String developmentActorRef,
      Authentication authentication) {
    access.authorize(new PolicyId(policyId), authentication, developmentActorRef);
    var document = documents.get(new PolicyId(policyId));
    byte[] digest = HexFormat.of().parseHex(document.sha256().substring("sha256:".length()));
    return ResponseEntity.ok()
        .contentType(MediaType.APPLICATION_PDF)
        .header(
            HttpHeaders.CONTENT_DISPOSITION,
            "attachment; filename=weather-income-shield-" + policyId + ".pdf")
        .header("Digest", "sha-256=" + Base64.getEncoder().encodeToString(digest))
        .header("X-Document-SHA256", document.sha256())
        .body(document.content());
  }
}
