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

## M1.1 Users and accounts

1. Predict: `0.1 + 0.2 == 0.3` in Java doubles? And `10L + 20L == 30L`?
   <details><summary>Answer</summary>false (0.30000000000000004), true. Money is whole paise in a
   long/BIGINT (ADR-0002).</details>
2. How does the database guarantee exactly one OUTSIDE account?
   <details><summary>Answer</summary>`CREATE UNIQUE INDEX accounts_single_outside ON accounts ((true))
   WHERE type = 'OUTSIDE'`: a unique index over the constant `true`, but only for OUTSIDE rows, so
   a second OUTSIDE row would duplicate the key.</details>
3. Which accounts may go negative, and what enforces it?
   <details><summary>Answer</summary>Only OUTSIDE: `CHECK (type = 'OUTSIDE' OR balance >= 0)`.
   OUTSIDE is the mirror of money that entered: after deposits of 1,000 rupees it is -1,000.</details>
4. Why is the app's UPDATE right on accounts limited to two columns?
   <details><summary>Answer</summary>The transfer path only changes `balance` and `entry_seq`; a
   bug (or attack) that tried to change `owner_user_id` is refused by the database.</details>
5. Change task: add a third demo user "meera". Break question: what happens if
   LEDGER_SEED_USER_PASSWORD is not set?
   <details><summary>Answer</summary>Add `new SeedUser("meera", "USER")` to `UserSeeder.USERS`.
   Unset: the runner logs a warning and seeds nothing; the app still starts.</details>

## M1.2 Transfers, entries and immutability

1. Name the two layers that stop `UPDATE entries ...` and say which one stops a superuser.
   <details><summary>Answer</summary>Privileges: ledger_app has no UPDATE/DELETE/TRUNCATE
   ("permission denied"). Triggers: `BEFORE UPDATE OR DELETE` (per row) and `BEFORE TRUNCATE`
   (per statement) raise "append-only"; triggers stop even the owner's ordinary statements (a
   superuser could still switch triggers off on purpose; the guard is against mistakes and the
   app, not the database administrator).</details>
2. Why does TRUNCATE need its own trigger?
   <details><summary>Answer</summary>TRUNCATE does not fire row-level DELETE triggers; it only
   fires statement-level TRUNCATE triggers.</details>
3. A transfer was wrong. If you cannot edit it, how is it corrected?
   <details><summary>Answer</summary>With a new REVERSAL transfer that moves the money back (M4.3);
   history shows both.</details>
4. Why can the tests not clean the database between tests, and what do they do instead?
   <details><summary>Answer</summary>DELETE/TRUNCATE are refused by design. One container per run;
   every test creates fresh users and accounts (LedgerFixtures).</details>

## M1.3 Zero-sum deferred trigger

1. Why is the zero-sum trigger DEFERRED?
   <details><summary>Answer</summary>Entries are inserted one at a time. After the first insert the
   sum is -amount, not zero. Deferred runs the check at COMMIT, when both entries exist.</details>
2. What does it protect if the Java code has a bug?
   <details><summary>Answer</summary>A wrong sign, a missing second entry, a wrong amount: the
   COMMIT fails, the whole transaction rolls back, nothing is saved (T6).</details>
3. Why is there a second trigger on transfers?
   <details><summary>Answer</summary>A transfer with zero entries sums to zero and inserts no
   entries, so the entries trigger never fires. The transfers trigger checks count >= 2.</details>
4. Predict: inside one transaction you run `SELECT now()`, sleep 50 ms, `SELECT now()`. Same value?
   <details><summary>Answer</summary>Yes: now() is the transaction start time. clock_timestamp()
   moves. That is why created_at uses clock_timestamp() after the lock (BUILD-PROMPT 5.5).</details>
5. Break question: name an unbalanced change the trigger does NOT catch.
   <details><summary>Answer</summary>Two entries that sum to zero but use the wrong accounts, or a
   cached balance updated wrongly (the trigger checks entries, not accounts.balance): the
   integrity job (M4.5) catches the second.</details>
6. Adding a balanced pair (+X, -X) to an OLD transfer keeps the sum at 0. What stops it?
   <details><summary>Answer</summary>V6: an entry may only be inserted in the same transaction
   that created its transfer (the transfer row's xmin must be the current transaction id).</details>

## M2.1 Transfer path

1. Walk through POST /transfers step by step (BUILD-PROMPT 6.1). Where does the transaction start
   and end, and what happens to the transfer row if the funds check fails?
   <details><summary>Answer</summary>`TransferService.post` is `@Transactional`: BEGIN on entry,
   COMMIT on return. Validate, insert the transfer (ON CONFLICT), read accounts, check funds,
   insert two entries, update two balances, COMMIT (deferred zero-sum check). A funds failure
   throws, Spring rolls back, so the transfer row and its key are gone too.</details>
2. Why does `{"amountPaise": 1.5}` get a 400 instead of moving 1 paisa?
   <details><summary>Answer</summary>`spring.jackson.deserialization.accept-float-as-int: false`.
   By default Jackson truncates 1.5 to 1: money silently changed.</details>
3. A client sends `{"...", "balance": 999999}`. What happens and why does it matter?
   <details><summary>Answer</summary>400 "Unknown field 'balance'". Ignoring unknown fields
   (Boot's default) hides client mistakes and invites mass-assignment bugs.</details>
4. Why is the memo `'; DROP TABLE entries; --` harmless?
   <details><summary>Answer</summary>Every SQL statement uses named parameters (`:memo`); the
   driver sends the value separately from the SQL text, so it is stored as plain text.</details>
5. Break question: what reaches the client when the database is down?
   <details><summary>Answer</summary>A generic 500 ProblemDetail "Something went wrong on our side";
   the stack trace goes only to the server log (ApiExceptionHandler.handleUnexpected).</details>

## M2.2 Idempotency and request hash

1. The app crashes before COMMIT. The client retries with the same key. What happens?
   <details><summary>Answer</summary>Nothing was saved (no transfer row, no key), so the retry
   runs the whole transfer normally and gets 201.</details>
2. The app commits, then crashes before replying. The client retries. What happens?
   <details><summary>Answer</summary>The INSERT ... ON CONFLICT finds the stored key, the hash
   matches, so the stored transfer is returned with 200 and `Idempotent-Replayed: true`; no
   second movement.</details>
3. Why not keep used keys in a Java HashMap?
   <details><summary>Answer</summary>It is empty after a restart and not shared between app
   instances; the unique index in Postgres survives both.</details>
4. Why hash a canonical string and not the raw request body?
   <details><summary>Answer</summary>Whitespace or field order would change raw bytes and turn a
   true retry into a 409 (test `jsonWhitespaceAndFieldOrderDoNotChangeTheRequestHash`).</details>
5. Change task: include the memo in the hash. Which existing test changes meaning?

## M3.1 Lost update, red then green

1. Draw the lost update with two transfers of 100 from Asha (balance 5,000).
   <details><summary>Answer</summary>
   T1 reads 5,000 · T2 reads 5,000 · T1 writes 4,900 · T2 writes 4,900 → 200 left Asha but her
   balance dropped by 100. Here the unique (account_id, seq) index caught it first (both took
   seq n+1), so the second failed instead of silently overwriting.</details>
2. What exactly does `FOR UPDATE` change?
   <details><summary>Answer</summary>The SELECT takes a row lock held until COMMIT. T2's SELECT
   waits for T1 to commit, then reads 4,900.</details>
3. Why is READ COMMITTED enough here?
   <details><summary>Answer</summary>Everything the decision needs (balance, entry_seq) is read
   under the row lock, after earlier writers committed; nobody can change those rows until we commit.</details>
4. Predict T2: 100 transfers of 100 paise at once from 5,000. How many succeed?
   <details><summary>Answer</summary>Exactly 50; 50 get 422; final balance 0.</details>

## M3.2 Deadlock, red then green

1. Draw the deadlock as text.
   <details><summary>Answer</summary>
   ```
   T1 (A->B): lock A ✔ ........ wants B ⏳ (T2 holds B)
   T2 (B->A): lock B ✔ ........ wants A ⏳ (T1 holds A)
   ```
   Each waits for the other forever; after deadlock_timeout (1 s) Postgres kills one: 40P01.</details>
2. How does sorting break the cycle?
   <details><summary>Answer</summary>Both lock the smaller id first. T2 (B->A) also asks for A
   first, so it waits before holding anything; T1 finishes, T2 continues. A cycle needs someone to
   hold a "bigger" lock while waiting for a "smaller" one, which sorted order never does. Same for
   the 3-account cycle A->B->C->A.</details>
3. Why can 10 identical requests at once (same key) still move money only once?
   <details><summary>Answer</summary>INSERT ... ON CONFLICT on the same key waits on the unique
   index until the first transaction commits, then sees the row and replays it (T1 concurrent).</details>
4. Break question: name an input that makes sorted locking slow (not wrong).
   <details><summary>Answer</summary>Many transfers on one hot account (e.g. every deposit uses
   OUTSIDE): they all queue on that row lock (measured in M9.1).</details>

## M3.3 Locking ADR

1. Defend pessimistic sorted locks against optimistic versions and SERIALIZABLE in 2 minutes
   (docs/adr/0001-locking-strategy.md).

## M4.1 Login and authorisation

1. Authentication vs authorisation: which one gives 401 and which 403? Give one example of each from this API.
   <details><summary>Answer</summary>401 = we do not know who you are (no or wrong Basic credentials).
   403 = we know you, but you may not do this (a USER calling /admin/..., or reading someone
   else's account).</details>
2. What is BOLA/IDOR, and which line of code stops it for `GET /accounts/{id}`?
   <details><summary>Answer</summary>Broken Object Level Authorisation: changing the id in the URL
   to read another user's object. `AccountController.requireReadable` compares the logged-in
   user's id (from the BCrypt-checked login, not the request) with the account's owner.</details>
3. Why is CSRF protection switched off, and what change would force us to switch it back on?
   <details><summary>Answer</summary>The browser never adds our credentials by itself: the client
   puts the Basic header on each request, and the 401 omits `WWW-Authenticate: Basic`, so the browser
   never caches credentials and a forged cross-site request has none. With that header (or a session
   cookie) the browser would attach credentials by itself and CSRF would matter.</details>
4. Why does a STAFF member get 403 on `POST /transfers` from a customer's account?
   <details><summary>Answer</summary>A transfer is the owner spending their own money. STAFF move
   money only through deposits, withdrawals and reversals (BUILD-PROMPT 6.1 step 1), which leave
   an audit row (M4.2).</details>
5. Break question: remove the ownership check in `TransferController`. Which test goes red?
   <details><summary>Answer</summary>`SecurityTest.userMovingSomeoneElsesMoneyIs403AndNothingMoves`.</details>

## M4.2 Deposits, withdrawals, audit log

1. Why must the audit row be written in the same transaction as the deposit, and not after it?
   <details><summary>Answer</summary>Then they commit or roll back together: a deposit can never
   exist without its audit row, and a failed deposit never leaves an audit row claiming it happened.
   An "after commit" write could crash in between.</details>
2. The audit row is inserted before the funds check. Why on purpose?
   <details><summary>Answer</summary>So `failedWithdrawalRollsBackItsAuditRowWithEverythingElse`
   really proves the rollback. If it were written after the check, a failed action would never write
   it and the test would pass even with a broken transaction.</details>
3. What does `Propagation.MANDATORY` on `AuditLog.record` protect against?
   <details><summary>Answer</summary>A caller without a transaction: the audit row would commit on
   its own (autocommit) and could disagree with the action. MANDATORY throws instead.</details>
4. Why does every deposit and withdrawal lock the same OUTSIDE row, and what does that cost?
   <details><summary>Answer</summary>Each one changes OUTSIDE's balance and entry_seq, so it takes
   OUTSIDE's row lock: all deposits/withdrawals queue behind each other (hot account). Measured in M9.1.</details>
5. Break question: delete the `/deposits` rule in `SecurityConfig`. Which test goes red?
   <details><summary>Answer</summary>`DepositWithdrawalTest.usersCannotDepositOrWithdrawEvenIntoTheirOwnAccount`.</details>

## M4.3 Reversal

1. Why do we post a new REVERSAL instead of deleting or editing the original transfer?
   <details><summary>Answer</summary>History is append-only (triggers + no UPDATE/DELETE grant): the
   books must show what happened and when. A reversal is a new, opposite movement; both stay visible,
   and as-of balances before the reversal are still correct.</details>
2. Ten staff members press "reverse" at the same moment with ten different keys. What stops ten reversals?
   <details><summary>Answer</summary>The unique index on `reverses_transfer_id`. The second INSERT waits
   on the index until the first commits, then fails with a unique violation, which we answer with 409.</details>
3. Why is there no "already reversed?" SELECT before the insert?
   <details><summary>Answer</summary>Two requests can both see "no" and both continue (check-then-act race);
   and a same-key retry must be a 200 replay, which a pre-check would wrongly turn into a 409.</details>
4. Ravi received 4,000 and spent 3,000. Why is the reversal refused instead of leaving Ravi at -3,000?
   <details><summary>Answer</summary>USER balances may never go negative (CHECK on accounts): a negative
   balance is money the bank lent without a decision. Staff must sort it out another way.</details>
5. Break question: remove `|r<id>` from the reversal request hash. Which test goes red?
   <details><summary>Answer</summary>`ReversalTest.sameKeyForADifferentReversalIs409NotAWrongReplay`
   (and `RequestHashTest.aReversalHashAlsoNamesTheReversedTransferAndOtherKindsAreUnchanged`).</details>

## M4.4 History and as-of balance

1. Why keyset paging (`seq > afterSeq`) instead of `OFFSET`?
   <details><summary>Answer</summary>OFFSET N makes the database read and throw away N rows every page
   (see the third plan in docs/explain/as-of-balance.txt: 200 rows read for 50 returned), and a new entry
   arriving between two requests shifts rows across pages. Keyset jumps straight to the next seq in the
   B-tree and is stable.</details>
2. What does "2026-12-11" mean as `at`, and why minus one microsecond?
   <details><summary>Answer</summary>The end of 11 Dec in Kolkata = 2026-12-11T18:29:59.999999Z. The query
   is `created_at <= at`; Postgres stores microseconds, so start-of-next-day minus 1 microsecond includes
   the whole day and nothing of the next.</details>
3. Two entries have the same created_at. Which balance_after is the answer, and how does each of the three
   Java versions get it right?
   <details><summary>Answer</summary>The later one (higher seq). Linear: keeps overwriting while at <= t.
   Binary search: searches the UPPER bound (first entry after t) and takes the one before it.
   TreeMap: `put` in seq order overwrites the same key, so the map holds the later balance.</details>
4. Why `(lo + hi) >>> 1` instead of `(lo + hi) / 2`?
   <details><summary>Answer</summary>`lo + hi` can overflow int for huge lists and go negative; the
   unsigned shift treats the sum as unsigned, so the midpoint stays correct.</details>
5. Break question: change the SQL to `ORDER BY seq DESC LIMIT 1` without the created_at filter. Which test goes red?
   <details><summary>Answer</summary>`HistoryApiTest.asOfBalanceIncludingEntriesAtTheSameInstant` and
   `sqlAsOfEqualsBinarySearchOverTheSameEntries` (it would always return the newest balance).</details>

## M4.5 Integrity job and random-operation test

1. Why keep a cached balance at all if it can drift from the entries?
   <details><summary>Answer</summary>Reading one row is O(1); summing every entry is O(n) and grows forever.
   The entries stay the truth; the integrity job proves the cache still agrees with them.</details>
2. Why does the check run in REPEATABLE READ?
   <details><summary>Answer</summary>All five queries see one snapshot, so the report is the ledger at one
   moment. Each single SQL statement is already consistent on its own; the snapshot matters as soon as a
   rule compares the results of two queries. (Bonus: why does `daily()` need its own @Transactional?
   A call on `this` skips Spring's proxy.)</details>
3. Why is `transfers_posted` incremented in `afterCommit` and not right after the INSERTs?
   <details><summary>Answer</summary>The transaction can still roll back (insufficient funds, the deferred
   zero-sum trigger, a lost connection). Only a commit moved money.</details>
4. What does T7 check that the integrity job alone would not?
   <details><summary>Answer</summary>That each outcome is the RIGHT one: a model predicts 201 vs 422 vs 409
   vs 400 for every operation. Books can be internally consistent and still wrong (e.g. a 422 that should
   have been a 201).</details>
5. T7 fails with "seed 12345". How do you replay exactly that run?
   <details><summary>Answer</summary>`.\mvnw.cmd test "-Dtest=RandomOperationsTest" "-Dprop.seed=12345"`
   (keep the quotes in PowerShell).</details>
6. Break question: remove the `lag()` rule from the integrity job. Which test goes red?
   <details><summary>Answer</summary>`IntegrityTest.catchesTimeGoingBackwardsAsSeqGoesUp`.</details>

## M4.6 Crash test

1. The JVM halts after the entries are inserted but before COMMIT. Why is the database clean afterwards?
   <details><summary>Answer</summary>The transaction never committed. When the connection dies, Postgres
   rolls back everything that transaction did (transfer row, entries, balance updates): atomicity.</details>
2. It halts after COMMIT, before the reply. What does the client see, and what should it do?
   <details><summary>Answer</summary>A broken connection, no answer, so it cannot know whether the money
   moved. It retries with the SAME Idempotency-Key and gets the stored result (200, Idempotent-Replayed),
   with no second movement.</details>
3. Why `Runtime.halt` and not `System.exit`?
   <details><summary>Answer</summary>`exit` runs shutdown hooks (Spring closes the context, the pool closes
   connections cleanly); `halt` stops at once, like a power cut, which is what we want to survive.</details>
4. Why run the jar as a separate process instead of inside the test JVM?
   <details><summary>Answer</summary>Halting would kill the test itself, and a crash inside one JVM is not
   the same as a dead server: here the OS closes the TCP connection to Postgres, as in real life.</details>
5. Break question: move `crashPoints.afterEntriesBeforeCommit()` to after the transaction (afterCommit). Which test goes red?
   <details><summary>Answer</summary>`CrashIT.T4_crashBeforeCommitLeavesNoTrace` (the transfer would be saved).</details>

## M5 Statement upload and exact matching

1. A bank sends a file where one row says `1500.00`. Why reject the whole file instead of saving the other rows?
   <details><summary>Answer</summary>Half a statement reconciles wrongly: the missing line would show up as
   MISSING_AT_BANK for a deposit the bank did receive. All or nothing, with every bad line listed.</details>
2. Why is the EXACT step O(n + m) and not O(n x m)?
   <details><summary>Answer</summary>Entries go into a HashMap keyed by (normalized reference, amount) once (m);
   each line then does one lookup (n). Comparing every line with every entry would be n x m.</details>
3. Two bank lines have the same reference and amount, and there is only one entry. What happens?
   <details><summary>Answer</summary>The first line (by id) takes the entry; the second goes on to later steps
   and, if nothing else fits, becomes a break (a duplicate bank line). Never silently dropped.</details>
4. Why do `matches` and `match_entries` use PARTIAL unique indexes?
   <details><summary>Answer</summary>A rejected suggestion stays as history, but its line and entry must be
   free to match again. `WHERE status <> 'REJECTED'` / `WHERE NOT released` makes uniqueness apply only to live rows.</details>
5. Why an advisory lock around a reconciliation run?
   <details><summary>Answer</summary>Two runs could both see the same entry as unmatched and both try to use it;
   the unique index would fail one of them half-way. The lock makes the second wait, then it sees the first's result.</details>
6. Break question: remove `if (ref.isEmpty()) continue;` from EXACT. Which test goes red, and why is it a real bug?
   <details><summary>Answer</summary>`ExactMatchTest.emptyReferencesAndOppositeDirectionsNeverMatchExactly`: every
   line without a reference would "exactly" match any entry without one of the same amount: a guess, not evidence.</details>

## M6-M7.2 Matching steps and breaks

1. Trace the 2D edit-distance table for "INV1032" vs "INV1023" (just the last 3 x 3 corner) and show why the answer is 2.
   <details><summary>Answer</summary>The first 4 characters are equal, so the diagonal carries 0 up to "INV1".
   Then "032" vs "023": 0=0 (diagonal 0), 3 vs 2 substitute (1), 2 vs 3 substitute (2). Inserting or deleting
   would cost at least as much. Bottom-right = 2.</details>
2. Why can the rolling version keep only two rows?
   <details><summary>Answer</summary>Cell (i, j) needs only (i-1, j-1), (i-1, j) and (i, j-1): the row above and the
   current row. Space drops from O(n x m) to O(min(n, m)); time stays O(n x m).</details>
3. In AMOUNT_DATE, why does the pointer `lo` never move backwards?
   <details><summary>Answer</summary>Lines are visited in (amount, date) order. An entry skipped for being too small,
   or too early for this line, is too small or too early for every later line as well.</details>
4. Why is FUZZY_REF restricted to the same amount bucket?
   <details><summary>Answer</summary>Correctness: INV-1023 and INV-1024 are one character apart but different payments.
   Speed: comparing only inside a bucket avoids n x m string comparisons.</details>
5. Subset sum is exponential. Why is that acceptable here, and which two prunings cut the search?
   <details><summary>Answer</summary>Hard caps: 20 candidates, groups of at most 5 (at most about 21,700 groups).
   Prunings: skip an amount that would overshoot the target; stop a branch when even the largest amounts left
   cannot reach it. Sorting largest first makes both bite early.</details>
6. Why stop at 2 solutions?
   <details><summary>Answer</summary>We only need to know "exactly one" (match it) versus "more than one" (do not guess:
   AMBIGUOUS_GROUP). Counting further would waste time.</details>
7. Why is AMOUNT_MISMATCH checked before declaring MISSING_IN_LEDGER and MISSING_AT_BANK?
   <details><summary>Answer</summary>A same-reference pair with a different amount is one problem (e.g. a fee was
   deducted), not two unrelated missing items. Reporting it as one tells the reviewer what to look at.</details>
8. Break question: in `Reconciler.amountDate`, remove the `timesChosen == 1` check. Which test goes red?
   <details><summary>Answer</summary>`MatchingStepsTest.amountDateNeedsUniquenessOnBothSides`: two lines would compete
   for one entry and the first would win by luck.</details>

## M7.3 Generator and T8

1. Why is the generator seeded, and what does "same seed, same scenario" buy us?
   <details><summary>Answer</summary>A failing T8 can be repeated exactly (`-Dt8.seed=...`), and the demo is the
   same every time. Randomness without a seed would make failures impossible to reproduce.</details>
2. Why are the planted amounts hand-picked instead of random?
   <details><summary>Answer</summary>GROUP searches sums of 2-5 leftover entries. Random amounts could accidentally add
   up to a leftover line and turn a planted MISSING_IN_LEDGER into a wrong group match; T8 would then fail by luck.</details>
3. Why does the ground truth expect three extra MISSING_AT_BANK breaks next to the AMBIGUOUS_GROUP?
   <details><summary>Answer</summary>The engine refuses to guess which 70,000 belongs to the 100,000 line, so all three
   candidates stay unmatched until a human decides. That is the price of "do not guess".</details>
4. Why does T8 need its own database?
   <details><summary>Answer</summary>Other tests leave unmatched deposits in the shared database. They would be loaded
   for the same dates and show up as extra MISSING_AT_BANK breaks, so "found breaks = planted problems" could not hold.</details>
5. Break question: change the typo line's date from 5 days off to 1 day off. What happens, and why is that correct?
   <details><summary>Answer</summary>AMOUNT_DATE (surest first) confirms it on amount and date alone before FUZZY_REF
   looks at it; the ground truth (FUZZY_REF suggestion) no longer matches and T8 fails.</details>

## M8.0-M8.1 UI scaffold and typed client

1. Where are the staff member's credentials kept, and why not in localStorage?
   <details><summary>Answer</summary>In a module variable (api/client.ts) and React state. Any script on the page
   (an XSS bug, a bad dependency) can read localStorage; memory dies with the tab. Cost: a reload signs out.</details>
2. How does the UI know the shape of `/breaks` without anyone typing an interface by hand?
   <details><summary>Answer</summary>springdoc writes the OpenAPI document; it is snapshotted to review-ui/openapi.json;
   openapi-typescript turns it into schema.d.ts; openapi-fetch checks every call against it at compile time.</details>
3. Why does `formatPaise` build a decimal string instead of dividing by 100?
   <details><summary>Answer</summary>Dividing gives a double: above 2^53 paise it can no longer hold every value, and
   0.1 + 0.2 style errors appear. The string keeps every digit; Intl.NumberFormat formats it exactly.</details>
4. What does CORS protect here, and what does it not?
   <details><summary>Answer</summary>It stops OTHER websites' scripts from reading API responses in a user's browser.
   It is not authentication: curl ignores CORS, so the API still checks Basic credentials on every request.</details>

## M8.2-M8.3 Break list, detail and actions

1. Why are `j`/`k` ignored while focus is in a text box?
   <details><summary>Answer</summary>Otherwise typing "jk" in an explanation would jump between rows. `isTyping` checks
   the event target (input, textarea, select, contenteditable) before acting.</details>
2. A difference is shown with a yellow background. Why also write "differs from the bank"?
   <details><summary>Answer</summary>Colour alone fails people who cannot see it (WCAG 1.4.1) and screen readers; the
   words carry the meaning, the colour only helps the eye.</details>
3. After "Save explanation", how does the list know the open count changed?
   <details><summary>Answer</summary>The mutation's onSuccess invalidates every "breaks", "break", "matches" and "match"
   query, so TanStack Query fetches them again from the API (the API is the truth, not local state).</details>
4. Why is the note rendered with `{b.note}` and never `dangerouslySetInnerHTML`?
   <details><summary>Answer</summary>React escapes text, so a note like `<img onerror=...>` shows as characters instead of
   running as script (stored XSS).</details>
5. Why do the detail pages need `<Suspense>` in Next 16?
   <details><summary>Answer</summary>With Cache Components, reading the URL is request-time data; Next prerenders the
   static shell and streams the part that needs the URL, which must sit inside a Suspense boundary.</details>

## M8.4 End-to-end and accessibility

1. What does the axe check catch, and what can it never catch?
   <details><summary>Answer</summary>Machine-checkable rules: contrast, missing labels, bad ARIA, duplicate ids.
   It cannot tell whether a label makes sense, whether the keyboard order is logical, or whether a screen
   reader user understands the page; that needs a person.</details>
2. Why can single-key shortcuts like `j` be an accessibility problem, and how is it solved here?
   <details><summary>Answer</summary>Speech-input users say words; a stray "j" in a dictated phrase moves the
   selection (WCAG 2.1.4). The header switch turns them off; Ctrl/Alt/Meta combinations are always ignored.</details>
3. The toast first failed axe with a contrast of 2.5:1. Was the design wrong?
   <details><summary>Answer</summary>Partly: Sonner's rich colours (green on light green) were weak, so they were
   removed. The remaining failure was the toast measured mid fade-in; the test now waits for opacity 1.</details>
4. Why does the e2e test need a fresh stack after 8 runs?
   <details><summary>Answer</summary>Each run explains one open break and history is append-only: nothing can be
   "un-explained". A new throwaway database brings back the 8 planted breaks.</details>

## M9.1 Benchmark

1. Transfers reach 103/s but `GET /me`, which does no ledger work, only 127/s. What does that tell you?
   <details><summary>Answer</summary>Most of each request's cost is paid before any ledger code runs: HTTP, the
   security filters and, most likely the biggest part, the BCrypt check of the Basic login (slow on purpose, to make
   password guessing expensive), on every request. The ledger work adds only about 20 %. (BCrypt alone was not measured.)</details>
2. Deposits and transfers have nearly the same rate. Why does the hot account still matter?
   <details><summary>Answer</summary>Every deposit waits for the one OUTSIDE row lock, so the slowest deposit delays all
   others: p95 is 45 % worse and p99 1.7 times worse. Rate hides queueing; tail latency shows it.</details>
3. Why is "everything on one laptop" a caveat?
   <details><summary>Answer</summary>k6, the API and Postgres compete for the same 6 cores, so the numbers compare
   scenarios with each other; they are not the capacity of a real server.</details>
4. How would you remove the hot-row bottleneck?
   <details><summary>Answer</summary>Several OUTSIDE shard accounts (each deposit picks one; reports sum them), or stop
   caching the OUTSIDE balance so nothing has to update one row (its balance is derived from entries).</details>

## M9.2 Application image

1. Why two stages in the Dockerfile?
   <details><summary>Answer</summary>Building needs Maven and a JDK (hundreds of MB); running needs only a JRE and the jar.
   The final image copies just the jar from the build stage: smaller, faster to pull, fewer tools for an attacker.</details>
2. Why run as a non-root user?
   <details><summary>Answer</summary>If the app is ever compromised, the attacker gets an unprivileged user with no shell and
   no home, not root inside the container (and fewer ways to break out of it).</details>
3. Inside Compose the API connects to `postgres:5432`, but from the laptop it is `localhost:5433`. Why?
   <details><summary>Answer</summary>Each container has its own localhost. Compose puts the services on one network where each
   is reachable by its service name; 5433 is only the port mapped on the host for tools running outside Docker.</details>
4. Why copy `pom.xml` and download dependencies before copying `src/`?
   <details><summary>Answer</summary>Docker caches each layer. Source changes no longer invalidate the dependency layer, so
   rebuilds after a code change skip the slow download.</details>
5. What does `depends_on: condition: service_healthy` add over plain `depends_on`?
   <details><summary>Answer</summary>Plain depends_on only waits for the container to START; the healthcheck waits until
   Postgres accepts connections (after its init scripts), so Flyway does not fail on the first start.</details>

## Review screen fixes (M8 follow-up)
1. Why did the tab title go generic after moving between screens, and why does setting `document.title` fix it?
2. Why should the screen refetch after a failed decision, not only after a successful one?
3. Break/change: remove the `:group` clause in `candidateEntries`. Which test fails, and what does the reviewer see?

## Audit fixes (D-055)
1. One transaction holds Asha's row and hangs. What happens to the next transfer from Asha, and why is a retry with the same key safe?
   <details><summary>Answer</summary>After 5 s Postgres cancels its SELECT ... FOR UPDATE (55P03) and the transaction rolls back,
   key included. The caller gets 503 and the retry is a fresh posting.</details>
2. Two uploads share 200 bank line ids in opposite order. Why can they deadlock although no row is locked with FOR UPDATE?
   <details><summary>Answer</summary>Inserting a value that another open transaction already put in a unique index waits for that
   transaction. Each upload waits for an id the other inserted: a cycle, 40P01.</details>
3. INV-1032 and INV-1023, same amount, same day. Why not confirm it automatically?
   <details><summary>Answer</summary>It may be a typo or two different payments. The engine cannot tell, so a person decides.</details>
4. Break/change: raise `maxGroupCandidates` to 22 in `aGroupIsNotConfirmedWhenMoreCandidatesExistThanAreChecked`. What changes, and why is the result still not a match?
