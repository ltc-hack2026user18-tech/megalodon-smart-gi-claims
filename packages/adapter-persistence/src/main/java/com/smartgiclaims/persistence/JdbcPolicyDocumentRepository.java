package com.smartgiclaims.persistence;

import com.smartgiclaims.application.document.PolicyDocument;
import com.smartgiclaims.application.port.persistence.PolicyDocumentRepository;
import com.smartgiclaims.domain.PolicyId;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;

public final class JdbcPolicyDocumentRepository implements PolicyDocumentRepository {
  private final JdbcClient jdbc;

  public JdbcPolicyDocumentRepository(JdbcClient jdbc) {
    this.jdbc = java.util.Objects.requireNonNull(jdbc, "jdbc must not be null");
  }

  @Override
  public Optional<PolicyDocument> find(PolicyId policyId) {
    return jdbc.sql("SELECT * FROM policy_documents WHERE policy_id = :policyId")
        .param("policyId", policyId.value())
        .query(JdbcPolicyDocumentRepository::map)
        .optional();
  }

  @Override
  public PolicyDocument saveImmutable(PolicyDocument document) {
    jdbc.sql(
            """
            INSERT INTO policy_documents (policy_id, content, sha256, generated_at)
            VALUES (:policyId, :content, :sha256, :generatedAt)
            ON CONFLICT (policy_id) DO NOTHING
            """)
        .param("policyId", document.policyId().value())
        .param("content", document.content())
        .param("sha256", document.sha256())
        .param("generatedAt", document.generatedAt().atOffset(ZoneOffset.UTC))
        .update();
    PolicyDocument stored = find(document.policyId()).orElseThrow();
    if (!stored.sha256().equals(document.sha256())
        || !Arrays.equals(stored.content(), document.content())) {
      throw new IllegalStateException("policy document already contains different content");
    }
    return stored;
  }

  private static PolicyDocument map(ResultSet resultSet, int rowNumber) throws SQLException {
    return new PolicyDocument(
        new PolicyId(resultSet.getObject("policy_id", java.util.UUID.class)),
        resultSet.getBytes("content"),
        resultSet.getString("sha256"),
        resultSet.getObject("generated_at", OffsetDateTime.class).toInstant());
  }
}
