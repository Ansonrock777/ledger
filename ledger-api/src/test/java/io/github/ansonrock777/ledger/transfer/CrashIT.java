package io.github.ansonrock777.ledger.transfer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.ansonrock777.ledger.support.PostgresTestDatabase;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * T4 (BUILD-PROMPT 6.3): a crash in the middle of a transfer never leaves half a transfer.
 *
 * <p>The real jar runs as a SEPARATE OS PROCESS (so the crash kills a whole JVM, like a power cut,
 * not a thread in this test). The {@code fault-test} profile arms {@link CrashPoints}, which halts
 * that JVM at the chosen moment. Then this test looks at the database directly.
 *
 * <p>Runs in Maven's integration-test phase (failsafe, after the jar is built), not with the unit
 * and Spring tests.
 */
class CrashIT {

    private static final String PASSWORD = "crash-test-password";

    private static PostgreSQLContainer postgres;
    private static long userAccount;
    private static long otherAccount;
    private static String userName;
    private static String staffName;

    private final List<Process> processes = new ArrayList<>();
    private final HttpClient http =
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    @BeforeAll
    static void startDatabaseAndSeed() throws Exception {
        postgres = PostgresTestDatabase.newContainer();
        postgres.start();
        CrashIT setup = new CrashIT();
        try {
            seed(setup);
        } finally {
            setup.stopAll(); // never leave the seeding JVM running, even if seeding fails
        }
    }

    private static void seed(CrashIT setup) throws Exception {
        // A normal run applies the migrations; then we seed users and money through the real API.
        App app = setup.start(null);
        try (Connection owner = owner()) {
            String hash = new BCryptPasswordEncoder(4).encode(PASSWORD);
            userName = "crash-user-" + UUID.randomUUID();
            staffName = "crash-staff-" + UUID.randomUUID();
            long user = insertUser(owner, userName, hash, "USER");
            long other = insertUser(owner, "crash-other-" + UUID.randomUUID(), hash, "USER");
            insertUser(owner, staffName, hash, "STAFF");
            userAccount = insertAccount(owner, user);
            otherAccount = insertAccount(owner, other);
        }
        HttpResponse<String> deposit = setup.post(
                app,
                "/deposits",
                staffName,
                UUID.randomUUID().toString(),
                "{\"accountId\": %d, \"amountPaise\": 100000, \"bankReference\": \"CRASH-SEED\"}"
                        .formatted(userAccount));
        assertThat(deposit.statusCode()).as(deposit.body()).isEqualTo(201);
    }

    @AfterAll
    static void stopDatabase() {
        if (postgres != null) {
            postgres.stop();
        }
    }

    @AfterEach
    void stopApps() {
        stopAll();
    }

    @Test
    void T4_crashBeforeCommitLeavesNoTrace() throws Exception {
        long before = balance(userAccount);
        long otherBefore = balance(otherAccount);
        long entriesBefore = count("SELECT count(*) FROM entries");
        String key = UUID.randomUUID().toString();

        App app = start(CrashPoints.BEFORE_COMMIT);
        assertThatThrownBy(() -> post(app, "/transfers", userName, key, transferBody(5_000)))
                .isInstanceOf(IOException.class); // the server vanished mid-request
        assertThat(app.process().waitFor(30, TimeUnit.SECONDS)).isTrue();
        assertThat(app.process().exitValue()).isEqualTo(CrashPoints.EXIT_CODE);

        // Postgres rolled back the open transaction when the connection died: nothing happened.
        assertThat(count("SELECT count(*) FROM transfers WHERE idempotency_key = ?", key))
                .isZero();
        assertThat(count("SELECT count(*) FROM entries")).isEqualTo(entriesBefore);
        assertThat(balance(userAccount)).isEqualTo(before);
        assertThat(balance(otherAccount)).isEqualTo(otherBefore);
        assertBooksBalance();

        // The key was rolled back too, so the caller's retry is a fresh posting: it moves the money once.
        App healthy = start(null);
        HttpResponse<String> retry = post(healthy, "/transfers", userName, key, transferBody(5_000));
        assertThat(retry.statusCode()).as(retry.body()).isEqualTo(201);
        assertThat(balance(userAccount)).isEqualTo(before - 5_000);
        assertThat(balance(otherAccount)).isEqualTo(otherBefore + 5_000);
        assertBooksBalance();
    }

    @Test
    void T4_crashAfterCommitThenRetryWithTheSameKeyReturnsTheOriginal() throws Exception {
        long before = balance(userAccount);
        String key = UUID.randomUUID().toString();

        App crashing = start(CrashPoints.AFTER_COMMIT);
        assertThatThrownBy(() -> post(crashing, "/transfers", userName, key, transferBody(7_000)))
                .isInstanceOf(IOException.class); // the caller never got an answer
        assertThat(crashing.process().waitFor(30, TimeUnit.SECONDS)).isTrue();
        assertThat(crashing.process().exitValue()).isEqualTo(CrashPoints.EXIT_CODE);

        // The COMMIT happened: the money moved, once.
        long transferId = count("SELECT id FROM transfers WHERE idempotency_key = ?", key);
        assertThat(balance(userAccount)).isEqualTo(before - 7_000);

        // The caller retries with the same key against a healthy server: the original answer, no second move.
        App healthy = start(null);
        HttpResponse<String> retry = post(healthy, "/transfers", userName, key, transferBody(7_000));
        assertThat(retry.statusCode()).as(retry.body()).isEqualTo(200);
        assertThat(retry.headers().firstValue("Idempotent-Replayed")).hasValue("true");
        assertThat(retry.body()).contains("\"id\":" + transferId);
        assertThat(balance(userAccount)).isEqualTo(before - 7_000);
        assertBooksBalance();
    }

    // ---------- the app process ----------

    record App(Process process, int port) {}

    /** Starts the jar in its own JVM; {@code faultPoint} null = a normal, healthy server. */
    App start(String faultPoint) throws Exception {
        int port;
        try (ServerSocket s = new ServerSocket(0)) {
            port = s.getLocalPort();
        }
        Path jar = Path.of(System.getProperty("ledger.jar", "target/ledger-api-0.1.0-SNAPSHOT.jar"))
                .toAbsolutePath();
        List<String> cmd = new ArrayList<>(List.of(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-Duser.timezone=UTC",
                // Same Windows short-TEMP-path workaround as in pom.xml (Tomcat's NIO needs a selector).
                "-Djdk.net.unixdomain.tmpdir="
                        + System.getProperty("jdk.net.unixdomain.tmpdir", System.getProperty("java.io.tmpdir")),
                "-jar",
                jar.toString(),
                "--server.port=" + port,
                "--spring.datasource.url=" + postgres.getJdbcUrl(),
                "--spring.datasource.username=" + PostgresTestDatabase.APP_USER,
                "--spring.datasource.password=" + PostgresTestDatabase.APP_PASSWORD,
                "--spring.flyway.user=" + postgres.getUsername(),
                "--spring.flyway.password=" + postgres.getPassword()));
        if (faultPoint != null) {
            cmd.add("--spring.profiles.active=fault-test");
            cmd.add("--ledger.fault.point=" + faultPoint);
        }
        // An empty working directory, so the app's optional ".env" import can never find the dev file.
        Path workDir = Files.createTempDirectory("ledger-crash-");
        Path log = workDir.resolve("app.log");
        Process process = new ProcessBuilder(cmd)
                .directory(workDir.toFile())
                .redirectErrorStream(true)
                .redirectOutput(log.toFile())
                .start();
        processes.add(process);
        App app = new App(process, port);
        waitUntilHealthy(app, log);
        return app;
    }

    private void waitUntilHealthy(App app, Path log) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(90);
        while (System.nanoTime() < deadline) {
            if (!app.process().isAlive()) {
                throw new IllegalStateException("app exited during start-up:\n" + tail(log));
            }
            try {
                HttpResponse<String> health = http.send(
                        HttpRequest.newBuilder(URI.create("http://localhost:%d/actuator/health".formatted(app.port())))
                                .timeout(Duration.ofSeconds(5))
                                .build(),
                        HttpResponse.BodyHandlers.ofString());
                if (health.statusCode() == 200) {
                    return;
                }
            } catch (IOException notYet) {
                // still starting
            }
            Thread.sleep(250);
        }
        throw new IllegalStateException("app did not become healthy in 90 s:\n" + tail(log));
    }

    private static String tail(Path log) throws IOException {
        List<String> lines = Files.readAllLines(log, StandardCharsets.UTF_8);
        return String.join("\n", lines.subList(Math.max(0, lines.size() - 40), lines.size()));
    }

    private void stopAll() {
        for (Process p : processes) {
            p.destroyForcibly();
        }
        processes.clear();
    }

    private HttpResponse<String> post(App app, String path, String user, String key, String json)
            throws IOException, InterruptedException {
        String basic = Base64.getEncoder().encodeToString((user + ":" + PASSWORD).getBytes(StandardCharsets.UTF_8));
        return http.send(
                HttpRequest.newBuilder(URI.create("http://localhost:%d%s".formatted(app.port(), path)))
                        .timeout(Duration.ofSeconds(30))
                        .header("Authorization", "Basic " + basic)
                        .header("Idempotency-Key", key)
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(json))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private static String transferBody(long paise) {
        return "{\"fromAccountId\": %d, \"toAccountId\": %d, \"amountPaise\": %d}"
                .formatted(userAccount, otherAccount, paise);
    }

    // ---------- the database, read directly ----------

    private static Connection owner() throws SQLException {
        return DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
    }

    private static long insertUser(Connection c, String name, String hash, String role) throws SQLException {
        try (PreparedStatement st =
                c.prepareStatement("INSERT INTO users (username, password_hash, role) VALUES (?, ?, ?) RETURNING id")) {
            st.setString(1, name);
            st.setString(2, hash);
            st.setString(3, role);
            return single(st);
        }
    }

    private static long insertAccount(Connection c, long owner) throws SQLException {
        try (PreparedStatement st =
                c.prepareStatement("INSERT INTO accounts (owner_user_id, type) VALUES (?, 'USER') RETURNING id")) {
            st.setLong(1, owner);
            return single(st);
        }
    }

    private static long balance(long account) throws SQLException {
        return count("SELECT balance FROM accounts WHERE id = ?", account);
    }

    /** One number from a parameterised query (never string-built SQL, even in tests). */
    private static long count(String sql, Object... params) throws SQLException {
        try (Connection c = owner();
                PreparedStatement st = c.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                st.setObject(i + 1, params[i]);
            }
            return single(st);
        }
    }

    private static long single(PreparedStatement st) throws SQLException {
        try (ResultSet rs = st.executeQuery()) {
            rs.next();
            return rs.getLong(1);
        }
    }

    /** The whole database: every cached balance equals its entries, and all entries sum to zero. */
    private static void assertBooksBalance() throws SQLException {
        assertThat(count("""
                        SELECT count(*) FROM accounts a
                        WHERE a.balance <> (SELECT coalesce(sum(amount), 0) FROM entries e WHERE e.account_id = a.id)
                        """)).isZero();
        assertThat(count("SELECT coalesce(sum(amount), 0) FROM entries")).isZero();
    }
}
