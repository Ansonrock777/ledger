# Starts the dev Postgres container and waits until its healthcheck passes.
# Plain command it wraps: docker compose up -d
# Then polls: docker inspect --format '{{.State.Health.Status}}' <container-id>
$ErrorActionPreference = 'Stop'
Push-Location "$PSScriptRoot\.."
try {
    if (-not (Test-Path .env)) { throw 'Missing .env: copy .env.example to .env and set real passwords' }
    $cfg = @{}
    foreach ($line in Get-Content .env) {
        if ($line -match '^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=\s*(.*?)\s*$') { $cfg[$Matches[1]] = $Matches[2] }
    }
    $port = if ($cfg['POSTGRES_PORT']) { $cfg['POSTGRES_PORT'] } else { '5433' }

    docker compose up -d
    if ($LASTEXITCODE -ne 0) { throw "docker compose up failed (exit $LASTEXITCODE). Is Docker running?" }

    for ($i = 1; $i -le 30; $i++) {
        $id = docker compose ps -q postgres
        if ($LASTEXITCODE -ne 0) { throw "docker compose ps failed (exit $LASTEXITCODE)" }
        if ($id) {
            $status = docker inspect --format '{{.State.Health.Status}}' $id
            if ($LASTEXITCODE -ne 0) { throw "docker inspect failed (exit $LASTEXITCODE)" }
            if ($status -eq 'healthy') { Write-Host "Postgres is healthy on localhost:$port"; exit 0 }
        }
        Start-Sleep -Seconds 2
    }
    throw 'Postgres did not become healthy in 60s. Run: docker compose logs postgres'
}
finally { Pop-Location }
