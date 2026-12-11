# Stops and removes the dev Postgres container; the data volume is kept.
# Plain command it wraps: docker compose down
$ErrorActionPreference = 'Stop'
Push-Location "$PSScriptRoot\.."
try {
    docker compose down
    if ($LASTEXITCODE -ne 0) { throw "docker compose down failed (exit $LASTEXITCODE)" }
    Write-Host 'Container removed. Data volume kept (use scripts/db-reset.ps1 to wipe it).'
}
finally { Pop-Location }
