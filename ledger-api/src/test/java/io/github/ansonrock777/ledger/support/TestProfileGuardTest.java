package io.github.ansonrock777.ledger.support;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

/**
 * Proves the safety net for tests that forget {@link IntegrationTest}: a plain {@code @SpringBootTest}
 * with no profile annotation still runs with profile "test" (from the test-classpath
 * config/application.properties), so the dev datasource settings never load.
 */
@SpringBootTest(classes = TestProfileGuardTest.Empty.class, webEnvironment = SpringBootTest.WebEnvironment.NONE)
class TestProfileGuardTest {

    @Configuration(proxyBeanMethods = false)
    static class Empty {}

    @Autowired
    Environment env;

    @Test
    void plainSpringBootTestRunsWithTestProfileAndNoDevDatasource() {
        assertThat(env.getActiveProfiles()).containsExactly("test");
        assertThat(env.getProperty("spring.datasource.url")).isNull();
        assertThat(env.getProperty("spring.flyway.user")).isNull();
    }
}
