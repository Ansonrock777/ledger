# Ledger

A small double-entry ledger with bank-statement reconciliation, built to learn how
money systems stay correct: no money lost, none created, none counted twice, even
under retries, concurrency and crashes.

**Status:** early setup (milestone M0). Not for real money.

## Stack

Java 25 · Spring Boot 4.2 · Postgres (Docker) · Next.js review page (later)

## Run the API (so far)

Requires JDK 25.

```powershell
cd ledger-api
.\mvnw.cmd spotless:check   # format check
.\mvnw.cmd verify           # compile and run tests
.\mvnw.cmd spring-boot:run  # start on http://localhost:8080
```

Health: `http://localhost:8080/actuator/health` returns `{"status":"UP"}`.

## Dev database (Postgres in Docker)

Requires Docker Desktop running. First time: copy `.env.example` to `.env` and set your own passwords.

```powershell
docker compose up -d                       # start Postgres in the background
docker compose ps                          # is it running and healthy?
docker compose logs -f postgres            # follow the database logs
docker compose exec postgres psql -U ledger_owner -d ledger   # open a SQL shell inside the container
docker compose down                        # stop and remove the container, KEEP the data volume
docker compose down -v                     # stop and DELETE the data volume (all dev data lost)
```

Helper scripts in `scripts/`: `db-up.ps1` (start, wait for healthy, check the roles exist), `db-down.ps1`,
`db-reset.ps1` (wipes data, asks you to type `wipe`), `db-psql.ps1 [-As app]`.

Postgres listens on `localhost:5433` (not 5432, so it never clashes with a local install).
Two roles: `ledger_owner` (superuser) runs migrations and owns tables; `ledger_app` is what the API uses
and can only SELECT and INSERT (UPDATE on a few tables later; never DELETE).
`db/init/` runs only on the first start with an empty volume.

## Layout

- `ledger-api/`: Spring Boot API (Maven project with its own wrapper)
- `docs/`: build spec, tasks, decisions, ADRs, concept notes
