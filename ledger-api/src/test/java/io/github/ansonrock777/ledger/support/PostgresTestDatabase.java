package io.github.ansonrock777.ledger.support;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.boot.flyway.autoconfigure.FlywayConnectionDetails;
import org.springframework.boot.jdbc.autoconfigure.JdbcConnectionDetails;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

/**
 * The throwaway Postgres for tests, built like the dev database: same image tag as
 * docker-compose.yml; the image creates the owner from POSTGRES_USER, and the same
 * db/init/01-roles.sh creates ledger_app and its grants. Spring starts it once per cached test
 * context; with {@link IntegrationTest} that is once per test run.
 *
 * <p>Flyway logs in as the container's owner ({@code @ServiceConnection} limited to
 * {@link FlywayConnectionDetails}); the application datasource logs in as {@code ledger_app}.
 * That mirrors production: migrations as owner, runtime as the least-privilege role.
 */
@TestConfiguration(proxyBeanMethods = false)
public class PostgresTestDatabase {

    public static final String APP_USER = "ledger_app";
    static final String APP_PASSWORD = "test-app-password";
    private static final Path REPO_ROOT = Path.of("..").toAbsolutePath().normalize();

    @Bean
    @ServiceConnection(type = FlywayConnectionDetails.class)
    PostgreSQLContainer postgres() {
        return new PostgreSQLContainer(composeImage())
                .withDatabaseName("ledger")
                .withUsername("ledger_owner")
                .withPassword("test-owner-password")
                .withEnv("LEDGER_APP_PASSWORD", APP_PASSWORD)
                .withCopyFileToContainer(
                        MountableFile.forHostPath(REPO_ROOT.resolve("db/init/01-roles.sh"), 0755),
                        "/docker-entrypoint-initdb.d/01-roles.sh");
    }

    @Bean
    JdbcConnectionDetails appConnection(PostgreSQLContainer postgres) {
        return new JdbcConnectionDetails() {
            @Override
            public String getJdbcUrl() {
                return postgres.getJdbcUrl();
            }

            @Override
            public String getUsername() {
                return APP_USER;
            }

            @Override
            public String getPassword() {
                return APP_PASSWORD;
            }
        };
    }

    /** Reads the postgres image tag from docker-compose.yml, so tests and dev cannot drift. */
    public static String composeImage() {
        try {
            String compose = Files.readString(REPO_ROOT.resolve("docker-compose.yml"));
            Matcher m =
                    Pattern.compile("(?m)^\\s*image:\\s*(postgres:\\S+)\\s*$").matcher(compose);
            if (!m.find()) {
                throw new IllegalStateException("No 'image: postgres:<tag>' line in docker-compose.yml");
            }
            return m.group(1);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read docker-compose.yml from " + REPO_ROOT, e);
        }
    }
}
