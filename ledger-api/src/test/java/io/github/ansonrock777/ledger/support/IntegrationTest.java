package io.github.ansonrock777.ledger.support;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

/**
 * Full Spring context on a Testcontainers Postgres, with MockMvc. Every test class uses exactly this
 * set of annotations, so Spring caches one context and the whole run shares one container.
 * Do not add context-changing annotations (@MockitoBean, extra @Import, properties) to a test
 * class: each variant starts another context and another Postgres.
 *
 * <p>The "test" profile switches off the dev datasource in application.yml, so these tests can
 * never reach the Compose database.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(PostgresTestDatabase.class)
public @interface IntegrationTest {}
