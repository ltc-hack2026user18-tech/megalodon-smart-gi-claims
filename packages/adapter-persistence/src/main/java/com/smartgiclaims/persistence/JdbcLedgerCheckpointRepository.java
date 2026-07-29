package com.smartgiclaims.persistence;

import com.smartgiclaims.application.port.ledger.LedgerBackend;
import com.smartgiclaims.application.port.ledger.OperationCursor;
import com.smartgiclaims.application.port.persistence.LedgerCheckpoint;
import com.smartgiclaims.application.port.persistence.LedgerCheckpointRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;

public final class JdbcLedgerCheckpointRepository implements LedgerCheckpointRepository {
  private final JdbcClient jdbc;

  public JdbcLedgerCheckpointRepository(JdbcClient jdbc) {
    this.jdbc = java.util.Objects.requireNonNull(jdbc, "jdbc must not be null");
  }

  @Override
  public Optional<LedgerCheckpoint> find(String consumerName, LedgerBackend backend) {
    return jdbc.sql(
            """
            SELECT * FROM ledger_checkpoints
            WHERE consumer_name = :consumerName AND ledger_backend = :backend
            """)
        .param("consumerName", consumerName)
        .param("backend", databaseValue(backend))
        .query(JdbcLedgerCheckpointRepository::map)
        .optional();
  }

  @Override
  public void save(LedgerCheckpoint checkpoint) {
    jdbc.sql(
            """
            INSERT INTO ledger_checkpoints (
                consumer_name, ledger_backend, cursor_value, updated_at
            ) VALUES (
                :consumerName, :backend, :cursorValue, :updatedAt
            )
            ON CONFLICT (consumer_name, ledger_backend) DO UPDATE
            SET cursor_value = EXCLUDED.cursor_value,
                updated_at = EXCLUDED.updated_at
            """)
        .param("consumerName", checkpoint.consumerName())
        .param("backend", databaseValue(checkpoint.backend()))
        .param("cursorValue", checkpoint.cursor().value())
        .param("updatedAt", checkpoint.updatedAt().atOffset(ZoneOffset.UTC))
        .update();
  }

  private static LedgerCheckpoint map(ResultSet resultSet, int rowNumber) throws SQLException {
    return new LedgerCheckpoint(
        resultSet.getString("consumer_name"),
        LedgerBackend.valueOf(resultSet.getString("ledger_backend").toUpperCase()),
        new OperationCursor(resultSet.getString("cursor_value")),
        resultSet.getObject("updated_at", OffsetDateTime.class).toInstant());
  }

  private static String databaseValue(Enum<?> value) {
    return value.name().toLowerCase(java.util.Locale.ROOT);
  }
}
