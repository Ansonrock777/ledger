# Starts the dev Postgres container, waits until its healthcheck passes, then checks that
# the init script really created ledger_app (a failed init still leaves a "healthy" server).
# Plain command it wraps: docker compose up -d
# Native commands are checked by exit code; $ErrorActionPreference stays 'Continue' so
# docker's progress lines on stderr never count as errors (PowerShell 5.1 would).
Push-Location "$PSScriptRoot\.." -ErrorAction Stop
try {
    . "$PSScriptRoot\_env.ps1"
    $cfg = Read-DotEnv

    docker compose up -d
    if ($LASTEXITCODE -ne 0) { throw "docker compose up failed (exit $LASTEXITCODE). Is Docker running?" }

    $id = docker compose ps -q postgres
    if ($LASTEXITCODE -ne 0 -or -not $id) { throw 'docker compose ps found no postgres container' }
    $state = ''; $status = ''
    for ($i = 1; $i -le 30; $i++) {
        $state = docker inspect --format '{{.State.Status}} {{.State.Health.Status}}' $id
        if ($LASTEXITCODE -ne 0) { throw "docker inspect failed (exit $LASTEXITCODE)" }
        $run, $status = $state -split ' '
        if ($status -eq 'healthy' -or $status -eq 'unhealthy' -or $run -eq 'exited') { break }
        Start-Sleep -Seconds 2
    }
    if ($status -ne 'healthy') { throw "Postgres is not healthy (state: $state). Run: docker compose logs postgres" }

    $hasRole = docker compose exec -T postgres psql -U $cfg['POSTGRES_USER'] -d $cfg['POSTGRES_DB'] -tAc "select 1 from pg_roles where rolname = 'ledger_app'"
    if ($LASTEXITCODE -ne 0 -or "$hasRole".Trim() -ne '1') {
        $restarts = docker inspect --format '{{.RestartCount}}' $id
        throw "Postgres is up but db/init did not finish (ledger_app missing, restarts=$restarts). See: docker compose logs postgres. Fix the init script, then run scripts/db-reset.ps1"
    }

    $port = (docker compose port postgres 5432) -replace '^.*:', ''
    Write-Host "Postgres is healthy on localhost:$port (roles ready)"
}
finally { Pop-Location }
