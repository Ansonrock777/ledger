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
