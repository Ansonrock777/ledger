# Tests in this project

A test is the app checking itself: "do this, did the right thing happen?".

**Example:** user 1 sends the same payment 10 times. The test checks the money moved once.

This lists 223 tests written in the code (some run many random cases). It says what exists, not whether it passed.

## The 8 main checks

| Test | In simple words |
| --- | --- |
| T1 | user 1 sends the same payment 10 times; money moves once |
| T2 | 100 payments at once with money for 50; exactly 50 succeed |
| T3 | users paying each other in circles never freeze |
| T4 | the app is killed mid-payment; nothing is half done |
| T5 | old lines cannot be edited or deleted |
| T6 | money cannot appear from nowhere |
| T7 | after many random payments the books still balance |
| T8 | a bank statement with 5 planted mistakes; all are found |

## How to run them

- Backend (from `ledger-api/`, Docker Desktop on): `.\mvnw.cmd verify`
- Screen unit tests (from `review-ui/`): `npm run test:unit`
- Browser tests: run `scripts/review-stack.ps1` from the repo root, then `npm run dev` in `review-ui/`, then `npm run test:e2e` in a second terminal

## Every test, by file

### [DatabaseSetupTest.java](../ledger-api/src/test/java/io/github/ansonrock777/ledger/DatabaseSetupTest.java)

- Flyway applied baseline as owner
- App runs as least privilege role
- App role cannot create tables
- Dev database settings are off in tests
- Sessions run in utc
- App role gets only select and insert on tables the owner creates
- Test database runs the compose major version

### [HealthEndpointTest.java](../ledger-api/src/test/java/io/github/ansonrock777/ledger/HealthEndpointTest.java)

- Health is up
- Env and other actuator endpoints are not exposed

### [AccountSchemaTest.java](../ledger-api/src/test/java/io/github/ansonrock777/ledger/account/AccountSchemaTest.java)

- Exactly one outside account exists
- Second outside account is refused
- User account cannot be created with negative balance
- User balance cannot be updated below zero
- Outside account may go negative
- User account must have an owner and outside must not
- App may update only balance and entry seq
- App cannot delete accounts

### [AsOfBalanceTest.java](../ledger-api/src/test/java/io/github/ansonrock777/ledger/account/AsOfBalanceTest.java)

- Hand picked cases
- Binary search and tree map equal the linear scan

### [HistoryApiTest.java](../ledger-api/src/test/java/io/github/ansonrock777/ledger/account/HistoryApiTest.java)

- Pages walk the whole history with no gaps or repeats
- Page size is capped at 100
- Bad parameters are 400
- Other peoples history and balance are 403
- As of balance including entries at the same instant
- A date means the end of that day in kolkata
- Sql as of equals binary search over the same entries

### [PaiseNotDoubleTest.java](../ledger-api/src/test/java/io/github/ansonrock777/ledger/account/PaiseNotDoubleTest.java)

- Double cannot add ten paise and twenty paise exactly
- Adding ten paise ten times in double is not one rupee
- Whole paise in a long are always exact
- A long holds far more money than this ledger will see

### [OpenApiSnapshotTest.java](../ledger-api/src/test/java/io/github/ansonrock777/ledger/api/OpenApiSnapshotTest.java)

- Review ui snapshot matches the live document
- The review ui may read the headers it needs
- Only the review ui origin may call the api from a browser

### [EnginePurityTest.java](../ledger-api/src/test/java/io/github/ansonrock777/ledger/architecture/EnginePurityTest.java)

- Engine has no framework dependencies
- Rule catches an engine class with a forbidden dependency

### [ApiExceptionHandlerTest.java](../ledger-api/src/test/java/io/github/ansonrock777/ledger/common/ApiExceptionHandlerTest.java)

- No connection or a cancelled statement is busy
- Any other database error is not

### [HostileInputTest.java](../ledger-api/src/test/java/io/github/ansonrock777/ledger/common/HostileInputTest.java)

- Control characters in text are 400
- An explanation of only exotic spaces or with nul is 400
- Amounts above the limit are 400 so balances cannot overflow
- Huge json bodies are refused
- Impossible dates in a statement are 400 with the line number
- Odd paths queries and logins are never 500

### [RequestIdFilterTest.java](../ledger-api/src/test/java/io/github/ansonrock777/ledger/common/RequestIdFilterTest.java)

- A request that blows up is not logged as a 200

### [RequestIdTest.java](../ledger-api/src/test/java/io/github/ansonrock777/ledger/common/RequestIdTest.java)

- A failed transfer can be followed in the json logs by its request id
- Every reply has an id and unsafe ids are replaced

### [IntegrityTest.java](../ledger-api/src/test/java/io/github/ansonrock777/ledger/integrity/IntegrityTest.java)

- The ledger built by all tests so far is consistent
- Catches a cached balance that disagrees with the entries
- Catches money created out of nothing and a wrong balance after
- Catches time going backwards as seq goes up
- A clock that steps back cannot make time go backwards in the ledger
- The daily run is scheduled at two in the morning and works
- The daily run has its own snapshot transaction
- The scan gets ten minutes but only inside its transaction
- Catches a gap in the entry numbers

### [MetricsTest.java](../ledger-api/src/test/java/io/github/ansonrock777/ledger/integrity/MetricsTest.java)

- Counters move on commits and replays but not on failures

### [ReconciliationApiTest.java](../ledger-api/src/test/java/io/github/ansonrock777/ledger/reconciliation/ReconciliationApiTest.java)

- Exact matches are saved and a rerun adds nothing
- Unknown statement is 404 and users cannot reconcile

### [ReconciliationRaceTest.java](../ledger-api/src/test/java/io/github/ansonrock777/ledger/reconciliation/ReconciliationRaceTest.java)

- The same file uploaded eight times at once is stored once
- Files sharing lines in opposite order never give 500 or duplicates
- Six runs of one statement at once match and raise breaks once
- Confirm and reject at once decide once and one break is explained once

### [ReconciliationSchemaTest.java](../ledger-api/src/test/java/io/github/ansonrock777/ledger/reconciliation/ReconciliationSchemaTest.java)

- The one allowed decision per table works
- Every other change is refused
- A decided match or explained break cannot change again
- Rows cannot be inserted half way along their one way path
- The app role can only update the decision columns

### [ReviewApiTest.java](../ledger-api/src/test/java/io/github/ansonrock777/ledger/reconciliation/ReviewApiTest.java)

- A typo becomes a suggestion that staff confirm once
- A rejected suggestion is never proposed again and its line becomes a break
- Breaks are listed opened and explained once
- An open break closes itself when a later run matches its line
- A pending suggestion leaves the old break open until a human confirms it
- Confirming a suggestion settles the old break
- An ambiguous group shows the entries it could not choose between
- Users cannot see or decide anything

### [T8ReconciliationTest.java](../ledger-api/src/test/java/io/github/ansonrock777/ledger/reconciliation/T8ReconciliationTest.java)

- T8: a statement with five planted problems

### [ScenarioGeneratorTest.java](../ledger-api/src/test/java/io/github/ansonrock777/ledger/reconciliation/demo/ScenarioGeneratorTest.java)

- Same seed same scenario different seed different amounts
- The engine reproduces the ground truth for any seed

### [EditDistanceTest.java](../ledger-api/src/test/java/io/github/ansonrock777/ledger/reconciliation/engine/EditDistanceTest.java)

- Hand traced cases
- Properties

### [ExactMatchTest.java](../ledger-api/src/test/java/io/github/ansonrock777/ledger/reconciliation/engine/ExactMatchTest.java)

- Normalization keeps only uppercase letters and digits
- Same normalized reference and same amount match
- Several with one key are paired one to one and extras are left for later steps
- Empty references and opposite directions never match exactly
- The same input in any order gives the same result

### [MatchingStepsTest.java](../ledger-api/src/test/java/io/github/ansonrock777/ledger/reconciliation/engine/MatchingStepsTest.java)

- Amount date matches a date shifted by two days
- Amount date does not guess between two candidates
- Amount date needs uniqueness on both sides
- Amount date respects the window
- Swapped digits become a suggestion when the amount agrees
- One character apart is not enough without the same amount
- Short references and rejected pairs are never suggested
- A typo inside the date window is still only a suggestion
- A similar reference outside the date window does not hide the suggestion
- The guides worked example
- A group is not confirmed when more candidates exist than are checked
- One line paid as three entries is a group match
- Two possible groups are an ambiguous group break
- Missing in ledger
- Missing at bank
- Amount mismatch is one break not two missing items
- Duplicate bank line
- Ambiguous group

### [ReconcilerPropertyTest.java](../ledger-api/src/test/java/io/github/ansonrock777/ledger/reconciliation/engine/ReconcilerPropertyTest.java)

- Output partitions the input and every match balances
- Result does not depend on input order

### [SubsetSumTest.java](../ledger-api/src/test/java/io/github/ansonrock777/ledger/reconciliation/engine/SubsetSumTest.java)

- The one group that pays one line
- Two different groups mean do not guess
- Caps are respected
- Every group sums exactly uses each entry once and counts agree with brute force

### [SecurityTest.java](../ledger-api/src/test/java/io/github/ansonrock777/ledger/security/SecurityTest.java)

- No credentials is 401
- Security errors are problem details without a browser login prompt
- Wrong password or unknown user is 401
- Basic login checks the bcrypt hash and me shows who you are
- No session is created
- Logs never print passwords or the authorization header
- User on a staff endpoint is 403
- User reading someone elses account is 403
- Ownership holds through a real basic login
- User moving someone elses money is 403 and nothing moves
- Transfer is recorded as initiated by the logged in user
- User opens accounts only for themself

### [UserSeederTest.java](../ledger-api/src/test/java/io/github/ansonrock777/ledger/security/UserSeederTest.java)

- Seeds demo users with bcrypt hashes and is safe to run twice

### [GeneratedStatementTest.java](../ledger-api/src/test/java/io/github/ansonrock777/ledger/statement/GeneratedStatementTest.java)

- Generated csv is a valid statement

### [StatementApiTest.java](../ledger-api/src/test/java/io/github/ansonrock777/ledger/statement/StatementApiTest.java)

- Good file is stored and can be read back
- Same file twice is refused
- A bank line id from an earlier statement is refused and nothing is saved
- Malformed rows are 400 with line numbers and nothing is saved
- Oversized file is refused
- Users cannot upload or read statements

### [StatementCsvTest.java](../ledger-api/src/test/java/io/github/ansonrock777/ledger/statement/StatementCsvTest.java)

- Good file with quotes bom and crlf
- Every bad row is reported with its line number and nothing is kept
- Wrong header empty file and non utf8 are refused
- Too many rows is refused without parsing them
- Error list is capped

### [PropertyCheckTest.java](../ledger-api/src/test/java/io/github/ansonrock777/ledger/support/PropertyCheckTest.java)

- Passing property runs every try
- System properties choose seed and tries
- Crashing generator still reports its seed
- Same seed gives same inputs
- Failure reports input and a replayable case seed
- Runtime exceptions also count as failures
- Rejects zero tries

### [TestProfileGuardTest.java](../ledger-api/src/test/java/io/github/ansonrock777/ledger/support/TestProfileGuardTest.java)

- Plain spring boot test runs with test profile and no dev datasource

### [ConcurrencyTest.java](../ledger-api/src/test/java/io/github/ansonrock777/ledger/transfer/ConcurrencyTest.java)

- T2: hundred concurrent transfers fifty succeed
- T3: opposing and cyclic transfers never deadlock
- T1: same request ten times concurrently moves money once
- Same key with ten different amounts at once moves one of them
- Withdrawals transfers and reversals at once never overdraw

### [ConstraintGuardsTest.java](../ledger-api/src/test/java/io/github/ansonrock777/ledger/transfer/ConstraintGuardsTest.java)

- Same idempotency key twice for one user is refused
- A transfer can be reversed only once
- Reversal must point at a transfer and others must not
- Deposits and withdrawals need a bank reference
- An entry of zero paise is refused
- Two entries with the same sequence number on one account are refused
- One transfer cannot have two entries on the same account
- The same bank file and the same bank line are refused twice
- Money columns are bigint paise
- App cannot write flyway history

### [CrashIT.java](../ledger-api/src/test/java/io/github/ansonrock777/ledger/transfer/CrashIT.java)

- T4: crash before commit leaves no trace
- T4: crash after commit then retry with the same key returns the original

### [CrashPointsTest.java](../ledger-api/src/test/java/io/github/ansonrock777/ledger/transfer/CrashPointsTest.java)

- Inert without the fault test profile even if a point is named
- Armed only with the profile and a point

### [DepositWithdrawalTest.java](../ledger-api/src/test/java/io/github/ansonrock777/ledger/transfer/DepositWithdrawalTest.java)

- Staff deposit moves money in from outside and writes an audit row
- Staff withdrawal moves money out to outside and writes an audit row
- Failed withdrawal rolls back its audit row with everything else
- Replayed deposit moves money once and writes one audit row
- The key is required everywhere and cannot be reused on another endpoint
- Users cannot deposit or withdraw even into their own account
- Bank reference is required
- Deposits go only to customer accounts
- Customer transfers write no audit row
- Audit rows can only be written inside a transaction

### [ImmutabilityTest.java](../ledger-api/src/test/java/io/github/ansonrock777/ledger/transfer/ImmutabilityTest.java)

- T5: hand edit of entry is refused
- Transfers are append only too
- Statements and statement lines are append only too
- Audit log is append only too
- App role has only select and insert on ledger tables

### [LockTimeoutTest.java](../ledger-api/src/test/java/io/github/ansonrock777/ledger/transfer/LockTimeoutTest.java)

- Every app connection has both timeouts
- A transfer stuck behind a lock fails fast saves nothing and can be retried
- A login that cannot be checked is busy not unauthorized

### [RandomOperationsTest.java](../ledger-api/src/test/java/io/github/ansonrock777/ledger/transfer/RandomOperationsTest.java)

- T7: random operations keep the books right
- T7: concurrent random run keeps the books right

### [RequestHashTest.java](../ledger-api/src/test/java/io/github/ansonrock777/ledger/transfer/RequestHashTest.java)

- Canonical string is kind from to amount reference
- Hash is sha256 hex of the canonical string
- Any change in the money movement changes the hash
- A reversal hash also names the reversed transfer and other kinds are unchanged

### [ReversalTest.java](../ledger-api/src/test/java/io/github/ansonrock777/ledger/transfer/ReversalTest.java)

- Staff reversal sends the money back and writes an audit row
- Second reversal is 409 and same key retry is a replay
- Ten reversals at once reverse once
- Ten same key reversals at once are one reversal and nine replays
- Receiver who spent the money blocks the reversal with 422
- Only transfers can be reversed
- Users cannot reverse even their own transfers
- Same key for a different reversal is 409 not a wrong replay

### [TransferApiTest.java](../ledger-api/src/test/java/io/github/ansonrock777/ledger/transfer/TransferApiTest.java)

- Create and read an account
- Account errors
- Asha sends ravi five hundred rupees
- Insufficient funds is 422 and saves nothing not even the key
- Validation errors are 400
- Decimal or text amounts are rejected not rounded
- Unknown fields are rejected never applied
- Unknown accounts are 404 and wrong account types are 422
- Error replies contain no internal detail
- Sql looking memo is stored as plain text
- T1: same request ten times moves money once
- Same key with a different request is 409
- Same key is scoped per user
- Json whitespace and field order do not change the request hash

### [ZeroSumTest.java](../ledger-api/src/test/java/io/github/ansonrock777/ledger/transfer/ZeroSumTest.java)

- Entries cannot be added to an already committed transfer
- Each zero sum trigger catches an unbalanced transfer on its own
- T6: unbalanced entries fail at commit
- T6: transfer with one entry fails at commit
- T6: transfer with no entries fails at commit
- Check waits for commit so the second entry can arrive
- Now is frozen for the whole transaction but clock timestamp moves

### [review.spec.ts](../review-ui/tests/e2e/review.spec.ts)

- log in, open a break, explain it (dark theme)
- light theme passes the same accessibility check
- confirm and reject a suggestion

### [compare.spec.ts](../review-ui/tests/unit/compare.spec.ts)

- references compare like the engine compares them
- differences between a bank line and an entry
- dates are Kolkata days
- rule names for people

### [money.spec.ts](../review-ui/tests/unit/money.spec.ts)

- paise become rupees with lakh grouping and two decimals
- amounts beyond float precision are still exact
