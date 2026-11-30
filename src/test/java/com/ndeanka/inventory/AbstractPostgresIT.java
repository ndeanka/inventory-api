package com.ndeanka.inventory;

import java.nio.file.Path;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

/**
 * One PostgreSQL container for all integration tests. The application connects as the non-owner
 * role {@code inventory_app}, so row-level security applies. Flyway runs as the container superuser.
 */
public abstract class AbstractPostgresIT {

  private static final String APP_ROLE = "inventory_app";

  private static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer("postgres:16-alpine")
          .withCopyFileToContainer(
              MountableFile.forHostPath(Path.of("docker/postgres/01-app-role.sql").toAbsolutePath()),
              "/docker-entrypoint-initdb.d/01-app-role.sql");

  static {
    POSTGRES.start();
  }

  @DynamicPropertySource
  static void postgresProperties(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
    registry.add("spring.datasource.username", () -> APP_ROLE);
    registry.add("spring.datasource.password", () -> APP_ROLE);
    registry.add("spring.flyway.user", POSTGRES::getUsername);
    registry.add("spring.flyway.password", POSTGRES::getPassword);
  }
}
