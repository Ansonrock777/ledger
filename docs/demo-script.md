# Demo script (3 minutes)

Six beats, about 30 seconds each. Prepare once: Docker Desktop running, `ledger-api` built
(`.\mvnw.cmd verify`), two terminals and a browser.

## Before recording

```powershell
.\scripts\review-stack.ps1        # throwaway Postgres + API with the demo scenario, reconciled
cd review-ui; npm run dev          # second terminal: review page on http://localhost:3000
```

Credentials of the throwaway stack (test values): `staff` / `e2e-staff-pw`, `asha` / `e2e-user-pw`.
Keep the `curl` lines below in a text file to paste.

## 1. The same request twice (0:00-0:30)

Send ₹100 from an asha account to a ravi account twice with the same `Idempotency-Key`. The demo
scenario books into asha's account 4; open one for ravi first
(`curl.exe -s -u ravi:e2e-user-pw -H "Content-Type: application/json" -d "{}" http://localhost:8080/accounts`,
note its `id`) and put both ids in `transfer.json`:
`{"fromAccountId": 4, "toAccountId": <ravi's id>, "amountPaise": 10000}`.

```powershell
curl.exe -s -u asha:e2e-user-pw -H "Idempotency-Key: demo-1" -H "Content-Type: application/json" --data-binary "@transfer.json" http://localhost:8080/transfers
```

Say: the second reply is `200` with `Idempotent-Replayed: true` and the same transfer id; money moved
once. A different body with the same key gets `409`. (Test: T1.)

## 2. A hundred at once (0:30-1:00)

Run the T2 test on screen: `.\mvnw.cmd test "-Dtest=ConcurrencyTest"`.
Say: 100 transfers race for money that covers 50; exactly 50 succeed, 50 get `422`, the balance ends at
0 and never went negative; and A→B with B→A at the same time never deadlocks (T3), because rows are
always locked in id order.

## 3. Kill the process mid-transfer (1:00-1:30)

Run the crash test: `.\mvnw.cmd verify "-Dtest=none" "-Dsurefire.failIfNoSpecifiedTests=false" "-Dit.test=CrashIT"`.
Say: it starts the real jar as its own process, halts the JVM after the entries are written but before
COMMIT: the database has nothing. Second run: halt after COMMIT, before the reply; a retry with the same
key returns the original transfer and moves nothing twice. (T4.)

## 4. The database refuses an edit (1:30-2:00)

```powershell
docker exec -it ledger-e2e-db psql -U ledger_owner -d ledger   # the throwaway DB (it has entries)
```
```sql
UPDATE entries SET amount = 999999 WHERE id = 1;   -- ERROR: UPDATE on entries is not allowed
DELETE FROM transfers WHERE id = 1;                -- ERROR: DELETE on transfers is not allowed
```
(`ledger_owner` is a superuser, so this shows the triggers; an UPDATE that matches no rows would just
say `UPDATE 0`, which is why the throwaway database with real entries is used.)
Say: history is append-only, enforced by triggers that stop even a superuser, and the app's database
role has no UPDATE/DELETE rights anyway. Mistakes are fixed with reversals. (T5.)

## 5. Reconcile the planted five (2:00-2:30)

Show the review-stack output line: `matched 19, suggested 1, breaks 8`. Open http://localhost:3000, sign in
as staff. Say: the generated statement has five planted problems: missing in ledger, missing at bank,
amount mismatch, duplicate bank line, ambiguous group. All five are found, nothing is matched wrongly
(T8); the three extra "missing at bank" lines are the candidates the engine refused to guess between.

## 6. Explain a break in the UI (2:30-3:00)

Press `j` to the amount mismatch, `Enter`, point at "differs from the bank" on the amount, press `e`,
type "Bank deducted a ₹5 fee; booked separately.", Save. Toast, status Explained, `Esc` back: the open
count drops by one. Optionally open Suggestions and confirm the INV-1032 / INV-1023 typo.

Close: "Every guarantee you saw is enforced by the database and proved by an automated test."
