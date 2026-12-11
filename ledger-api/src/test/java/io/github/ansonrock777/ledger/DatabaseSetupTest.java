package io.github.ansonrock777.ledger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.ansonrock777.ledger.support.IntegrationTest;
import io.github.ansonrock777.ledger.support.PostgresTestDatabase;
import java.sql.Connection;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** M0.3 "hello" test: a throwaway Postgres boots, Flyway migrates it as owner, the app runs as ledger_app. */
@IntegrationTest
class DatabaseSetupTest {

    @Autowired
    JdbcClient jdbc;

    @Autowired
    PostgreSQLContainer postgres;

    @Test
    void flywayAppliedBaselineAsOwner() {
        var row = jdbc.sql("select installed_by, success from flyway_schema_history where version = '1'")
                .query((rs, n) -> rs.getString("installed_by") + "/" + rs.getBoolean("success"))
                .single();
        assertThat(row).isEqualTo("ledger_owner/true");
    }

    @Test
    void appRunsAsLeastPrivilegeRole() {
        String user = jdbc.sql("select current_user").query(String.class).single();
        assertThat(user).isEqualTo(PostgresTestDatabase.APP_USER);
    }

    @Test
    void appRoleCannotCreateTables() {
        assertThatThrownBy(() -> jdbc.sql("create table sneaky (id int)").update())
                .isInstanceOf(BadSqlGrammarException.class)
                .rootCause()
                .hasMessageContaining("permission denied for schema public");
    }

    @Test
    void devDatabaseSettingsAreOffInTests(@Autowired Environment env, @Autowired DataSource dataSource)
            throws SQLException {
        assertThat(env.getActiveProfiles()).contains("test");
        assertThat(env.getProperty("spring.datasource.url")).isNull();
        try (Connection c = dataSource.getConnection()) {
            assertThat(c.getMetaData().getURL()).isEqualTo(postgres.getJdbcUrl());
        }
    }

    @Test
    void sessionsRunInUtc() {
        assertThat(jdbc.sql("show timezone").query(String.class).single()).isEqualTo("UTC");
    }

    @Test
    void testDatabaseUsesTheComposeImageTag() {
        assertThat(postgres.getDockerImageName()).isEqualTo(PostgresTestDatabase.composeImage());
        String version = jdbc.sql("show server_version").query(String.class).single();
        assertThat(version).startsWith(PostgresTestDatabase.composeImage().substring("postgres:".length()));
    }
}
