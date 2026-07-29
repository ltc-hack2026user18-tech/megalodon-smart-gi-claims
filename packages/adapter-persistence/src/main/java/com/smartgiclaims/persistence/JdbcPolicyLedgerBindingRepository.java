package com.smartgiclaims.persistence;

import com.smartgiclaims.application.port.ledger.LedgerBackend;
import com.smartgiclaims.application.port.ledger.LedgerPolicyRef;
import com.smartgiclaims.application.port.persistence.PolicyLedgerBinding;
import com.smartgiclaims.application.port.persistence.PolicyLedgerBindingRepository;
import com.smartgiclaims.domain.ActorRef;
import com.smartgiclaims.domain.PolicyId;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

public final class JdbcPolicyLedgerBindingRepository implements PolicyLedgerBindingRepository {
  private final JdbcClient jdbc;

  public JdbcPolicyLedgerBindingRepository(JdbcClient jdbc) {
    this.jdbc = java.util.Objects.requireNonNull(jdbc, "jdbc must not be null");
  }

  @Override
  public void saveImmutable(PolicyLedgerBinding binding) {
    jdbc.sql(
            """
            INSERT INTO policy_ledger_bindings (
              policy_id, policyholder_ref, ledger_backend, ledger_network, ledger_policy_ref,
                contract_schema_version, bound_at
            ) VALUES (
              :policyId, :policyholderRef, :ledgerBackend, :ledgerNetwork, :ledgerPolicyRef,
                :contractSchemaVersion, :boundAt
            )
            ON CONFLICT (policy_id) DO NOTHING
            """)
        .param("policyId", binding.policyId().value())
        .param("policyholderRef", binding.policyholder().value())
        .param("ledgerBackend", binding.backend().name().toLowerCase(Locale.ROOT))
        .param("ledgerNetwork", binding.network())
        .param("ledgerPolicyRef", binding.policyRef().value())
        .param("contractSchemaVersion", binding.contractSchemaVersion())
        .param("boundAt", binding.boundAt().atOffset(ZoneOffset.UTC))
        .update();

    PolicyLedgerBinding stored = findByPolicyId(binding.policyId()).orElseThrow();
    if (!sameBindingIdentity(stored, binding)) {
      throw new IllegalStateException("policy is already bound to a different ledger reference");
    }
  }

  @Override
  public Optional<PolicyLedgerBinding> findByPolicyId(PolicyId policyId) {
    return jdbc.sql("SELECT * FROM policy_ledger_bindings WHERE policy_id = :policyId")
        .param("policyId", policyId.value())
        .query(JdbcPolicyLedgerBindingRepository::map)
        .optional();
  }

  @Override
  public List<PolicyLedgerBinding> listByPolicyholder(
      ActorRef policyholder,
      Optional<Instant> boundBefore,
      Optional<PolicyId> policyIdBefore,
      int limit) {
    var query =
        jdbc.sql(
            """
            SELECT *
            FROM policy_ledger_bindings
            WHERE policyholder_ref = :policyholderRef
              AND (
                CAST(:boundBefore AS TIMESTAMPTZ) IS NULL
                OR bound_at < CAST(:boundBefore AS TIMESTAMPTZ)
                OR (
                  bound_at = CAST(:boundBefore AS TIMESTAMPTZ)
                  AND policy_id < CAST(:policyIdBefore AS UUID)
                )
              )
            ORDER BY bound_at DESC, policy_id DESC
            LIMIT :limit
            """);
    query =
        query
            .param("policyholderRef", policyholder.value())
            .param(
                "boundBefore",
                boundBefore.map(value -> value.atOffset(ZoneOffset.UTC)).orElse(null))
            .param("policyIdBefore", policyIdBefore.map(PolicyId::value).orElse(null))
            .param("limit", limit);
    return query.query(JdbcPolicyLedgerBindingRepository::map).list();
  }

  private static PolicyLedgerBinding map(ResultSet resultSet, int rowNumber) throws SQLException {
    return new PolicyLedgerBinding(
        new PolicyId(resultSet.getObject("policy_id", UUID.class)),
        new ActorRef(resultSet.getString("policyholder_ref")),
        LedgerBackend.valueOf(resultSet.getString("ledger_backend").toUpperCase(Locale.ROOT)),
        resultSet.getString("ledger_network"),
        new LedgerPolicyRef(resultSet.getString("ledger_policy_ref")),
        resultSet.getString("contract_schema_version"),
        resultSet.getObject("bound_at", OffsetDateTime.class).toInstant());
  }

  private static boolean sameBindingIdentity(
      PolicyLedgerBinding stored, PolicyLedgerBinding requested) {
    return stored.policyId().equals(requested.policyId())
        && stored.policyholder().equals(requested.policyholder())
        && stored.backend() == requested.backend()
        && stored.network().equals(requested.network())
        && stored.policyRef().equals(requested.policyRef())
        && stored.contractSchemaVersion().equals(requested.contractSchemaVersion());
  }
}
