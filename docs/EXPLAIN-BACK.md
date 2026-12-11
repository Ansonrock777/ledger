# Explain-back questions

Study list for after the build (D-019). One section per task. Try each question out loud
first, then open the answer. The goal: explain it in 2 minutes with no notes, and make the
change task with AI off.

## M0.1 Backend skeleton

1. What does `mvnw.cmd` do the first time you run it, and why is the Maven zip's SHA-256 in
   `.mvn/wrapper/maven-wrapper.properties`?
   <details><summary>Answer</summary>It downloads the exact Maven version named there and
   checks the zip against the hash, so everyone (and CI) builds with the same Maven and a
   tampered download is rejected. No global Maven install needed.</details>
2. Why does `pom.xml` list `spring-boot-starter-webmvc` with no version?
   <details><summary>Answer</summary>The parent `spring-boot-starter-parent` 4.2.0 manages
   versions of hundreds of libraries that are known to work together. Override only with reason.</details>
3. Why is only the `health` actuator endpoint exposed?
   <details><summary>Answer</summary>Other endpoints (env, beans, heapdump) leak config and
   secrets. Expose the minimum.</details>
4. Change task: expose `/actuator/info` too and add a test that it returns 200.
5. Break question: delete `@SpringBootApplication`. What fails, and how does the test show it?

## M0.2 Postgres in Docker

1. You ran `docker compose down` and then `up` again. Is your data still there? Why? What if
   you had used `down -v`?
   <details><summary>Answer</summary>Yes. `down` removes the container, but the database files
   live in the named volume `ledger-pgdata`, which is outside the container. `down -v` also
   deletes the volume, so all dev data is gone and the init scripts run again on the next start.</details>
2. You changed `db/init/01-roles.sh` but nothing changed. Why? Name two ways to apply it.
   <details><summary>Answer</summary>Init scripts in `/docker-entrypoint-initdb.d` run only
   on the first start with an empty volume. Ways: (a) wipe the volume (`scripts/db-reset.ps1`,
   which runs `down -v`) so it runs again; (b) run the changed SQL by hand with
   `scripts/db-psql.ps1`, or move it into a Flyway migration.</details>
3. The API, running in its own container, cannot reach the database at `localhost:5433`. Why,
   and what host name works?
   <details><summary>Answer</summary>Inside a container, `localhost` is that container itself.
   5433 is a port on your Windows host. On the Compose network the database is reachable by its
   service name: `postgres:5432`.</details>
4. Why do the tests use a different database from the one you use by hand?
   <details><summary>Answer</summary>Tests need a clean, known state every run and must not
   destroy or depend on your dev data. Testcontainers starts a throwaway Postgres (same image
   tag) per run and removes it afterwards.</details>
5. Why does `scripts/db-psql.ps1` connect with `-h postgres` instead of the socket?
   <details><summary>Answer</summary>The image trusts socket and localhost connections without
   a password. Going through the network address forces a real password check, so you test
   the same auth path the app uses.</details>
6. Why does the init script run `SET log_statement = 'none'` before `CREATE ROLE`?
   <details><summary>Answer</summary>The server logs DDL (`log_statement=ddl`), and that also
   applies during init, so the password would appear in `docker compose logs` (it did, once:
   D-018).</details>
7. Change task: add `-c log_min_duration_statement=50` to the Postgres `command` and show slow
   statements in the logs (try `select pg_sleep(0.1);`).
8. Break question: name one thing that goes wrong if the image tag is `latest`.
   <details><summary>Answer</summary>A new major (say 19) gets pulled one day; its data
   directory format is incompatible with your volume, so Postgres refuses to start, or tests
   and dev run different versions and a bug shows up on only one.</details>

## M0.3 Flyway, Testcontainers, ArchUnit, property helper

1. Which database user runs the migrations and which one does the app use at runtime? Where is
   each set, in dev and in tests?
   <details><summary>Answer</summary>Migrations: the owner (`ledger_owner`). Runtime:
   `ledger_app`. Dev: `spring.flyway.user/password` vs `spring.datasource.*` in application.yml,
   filled from the repo-root `.env`. Tests: `@ServiceConnection(type = FlywayConnectionDetails.class)`
   gives Flyway the container owner; a `JdbcConnectionDetails` bean gives the app `ledger_app`
   (support/PostgresTestDatabase.java).</details>
2. Why must the app not run as the owner in tests?
   <details><summary>Answer</summary>The owner (a superuser) can do anything, so a missing
   GRANT would only show up in production. Running as `ledger_app` in tests proves the grants.</details>
3. How do the tests make sure they use the same Postgres version as Compose?
   <details><summary>Answer</summary>`PostgresTestDatabase.composeImage()` reads the `image:` line
   from docker-compose.yml; `DatabaseSetupTest` checks the tag and the server version.</details>
4. A test forgets `@IntegrationTest`. Why can it not reach your dev database by accident?
   <details><summary>Answer</summary>`src/test/resources/config/application.properties` (test
   classpath only) sets `spring.profiles.active=test` for every test context, and the dev
   datasource block in application.yml is off under `test`. With no container there is no
   datasource, so the test fails to start instead of touching dev data.</details>
5. A property test fails in CI with "case seed: 123456". How do you replay exactly that input on
   your laptop?
   <details><summary>Answer</summary>`.\mvnw.cmd test "-Dtest=ThatTest" "-Dprop.seed=123456" "-Dprop.tries=1"`
   (quotes matter in PowerShell, which splits `-Dprop.seed` at the dot). The input is built from a
   generator seeded with the case seed, so it is the same input (on the same JDK major).</details>
6. Why did the first Testcontainers run fail with `invalid value for parameter "TimeZone": "Asia/Calcutta"`?
   <details><summary>Answer</summary>Java on Windows maps "India Standard Time" to the old alias
   Asia/Calcutta; the Postgres JDBC driver sends the JVM zone at login; the postgres:18 Docker image
   has no legacy zone names. Fix: the JVM runs in UTC (D-021).</details>
7. Change task: make `PropertyCheck` print the try number in hex as well. Break question: what
   goes wrong if each try used `new Random()` with no seed?

## M0.4 CI and project settings

1. Why can CI run the Testcontainers tests without Docker Compose?
   <details><summary>Answer</summary>GitHub's ubuntu runners have Docker; Testcontainers starts
   its own Postgres from the same image tag and removes it after. The Compose dev DB is only for
   running the app by hand.</details>
2. Why does the gitleaks job check out with `fetch-depth: 0`?
   <details><summary>Answer</summary>The action scans every commit in the push or PR range, not
   just the tip, so a secret added in one commit and deleted in the next is still caught; a
   shallow clone would not contain those commits. Older history is rescanned by the weekly run.</details>
3. What does `.claude/settings.json` block, and how does the migration hook decide?
   <details><summary>Answer</summary>Claude's Read/Edit tools on `.env` files (not shell
   commands); asks before commit, push, PR merge and `docker compose down -v`. The hook runs
   `git ls-files --error-unmatch` on the edited path: tracked by git (staged or committed) under
   db/migration = treated as applied = exit 2 (blocked).</details>
4. Break question: name one way a secret can still leak even with gitleaks in CI.
   <details><summary>Answer</summary>It is pushed first and scanned after, so it is already on
   GitHub (rotate it); or it has low entropy / an unusual format no rule matches; or it is in a
   log or screenshot, not in git.</details>
