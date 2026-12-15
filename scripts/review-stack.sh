#!/usr/bin/env bash
# CI twin of review-stack.ps1 (use that one on Windows): a throwaway Postgres on port 5434 and the
# packaged API jar on port 8080 with demo data, its statement uploaded and reconciled. Every password
# is a fixed TEST value for this throwaway database. Never touches .env or the dev database.
# Build the jar first: cd ledger-api && ./mvnw package
set -euo pipefail
cd "$(dirname "$0")/.."

container=ledger-e2e-db
owner_pw=e2e-owner-pw
app_pw=e2e-app-pw
staff_pw=e2e-staff-pw
image=$(grep -oE 'postgres:[0-9]\S*' docker-compose.yml | head -1)

docker run -d --name "$container" -p 5434:5432 \
  -e POSTGRES_USER=ledger_owner -e "POSTGRES_PASSWORD=$owner_pw" -e POSTGRES_DB=ledger \
  -e "LEDGER_APP_PASSWORD=$app_pw" -v "$PWD/db/init:/docker-entrypoint-initdb.d:ro" "$image" >/dev/null

# The init scripts run on a socket-only server first; -h waits for the real one on TCP.
if ! timeout 60 bash -c "until docker exec $container pg_isready -q -h 127.0.0.1 -U ledger_owner; do sleep 1; done"; then
  echo "The database did not start in 60 s:"
  docker logs "$container"
  exit 1
fi

# An empty working directory, so the app's optional .env import can never find the dev file.
work=ledger-api/target/review-stack
mkdir -p "$work"
cp ledger-api/target/ledger-api-*.jar "$work/app.jar"
cd "$work"
java -Duser.timezone=UTC -jar app.jar --spring.profiles.active=demo \
  --spring.datasource.url=jdbc:postgresql://localhost:5434/ledger \
  --spring.datasource.username=ledger_app "--spring.datasource.password=$app_pw" \
  --spring.flyway.user=ledger_owner "--spring.flyway.password=$owner_pw" \
  --ledger.seed.user-password=e2e-user-pw "--ledger.seed.staff-password=$staff_pw" \
  --ledger.demo.dir=demo-data >api.log 2>&1 &
echo $! >../review-stack.pid

# Not just "healthy": the demo deposits are booked after the server is already answering.
if ! timeout 90 bash -c 'until grep -q "Demo data loaded" api.log; do sleep 1; done'; then
  tail -40 api.log
  exit 1
fi

csv=$(ls demo-data/*/statement.csv | head -1)
id=$(curl -sSf -u "staff:$staff_pw" -F "file=@$csv;type=text/csv" localhost:8080/statements | grep -oE '"id":[0-9]+' | head -1 | cut -d: -f2)
curl -sSf -u "staff:$staff_pw" -H 'Content-Type: application/json' -d "{\"statementId\": $id}" localhost:8080/reconciliations
echo
