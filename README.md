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

## Layout

- `ledger-api/`: Spring Boot API (Maven project with its own wrapper)
- `docs/`: build spec, tasks, decisions, ADRs, concept notes
