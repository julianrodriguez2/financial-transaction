package com.reconforge;

import static org.assertj.core.api.Assertions.assertThat;

import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
class FlywayMigrationIntegrationTest {

  @Container
  static final PostgreSQLContainer<?> POSTGRES =
      new PostgreSQLContainer<>("postgres:17-alpine")
          .withDatabaseName("flyway_test")
          .withUsername("reconforge")
          .withPassword("reconforge");

  @Test
  void migratesAnEmptyPostgresDatabase() {
    DataSource dataSource =
        new DriverManagerDataSource(
            POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());

    Flyway flyway = Flyway.configure().dataSource(dataSource).load();

    assertThat(flyway.migrate().migrationsExecuted).isEqualTo(7);
    assertThat(
            new org.springframework.jdbc.core.JdbcTemplate(dataSource)
                .queryForObject(
                    "select metadata_value from application_metadata where metadata_key = 'schema_baseline'",
                    String.class))
        .isEqualTo("V1");
    assertThat(
            new org.springframework.jdbc.core.JdbcTemplate(dataSource)
                .queryForObject(
                    "select count(*) from information_schema.tables where table_name in ('users', 'user_roles', 'audit_events', 'column_mappings', 'import_batches', 'imported_files', 'transactions', 'import_row_errors', 'matching_rules', 'matching_rule_snapshots', 'reconciliation_jobs', 'reconciliation_results', 'resolutions', 'resolution_history')",
                    Long.class))
        .isEqualTo(14L);
  }
}
