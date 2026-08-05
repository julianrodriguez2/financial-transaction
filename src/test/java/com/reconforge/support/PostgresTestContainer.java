package com.reconforge.support;

import org.testcontainers.containers.PostgreSQLContainer;

public final class PostgresTestContainer {

  private PostgresTestContainer() {}

  public static PostgreSQLContainer<?> create() {
    return new PostgreSQLContainer<>("postgres:17-alpine")
        .withDatabaseName("reconforge_test")
        .withUsername("reconforge")
        .withPassword("reconforge");
  }
}
