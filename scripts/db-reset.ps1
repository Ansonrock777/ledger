# DESTRUCTIVE: wipes the dev database volume, then starts a fresh Postgres.
# Plain command it wraps: docker compose down -v   (then scripts/db-up.ps1)
param([switch]$Force)
Push-Location "$PSScriptRoot\.." -ErrorAction Stop
try {
    Write-Host 'WARNING: this runs "docker compose down -v".' -ForegroundColor Yellow
    Write-Host 'It deletes the ledger-pgdata volume and ALL dev database data.' -ForegroundColor Yellow
    Write-Host 'Init scripts in db/init will run again on the next start.' -ForegroundColor Yellow
    if (-not $Force) {
        if ((Read-Host 'Type "wipe" to continue') -cne 'wipe') { Write-Host 'Cancelled. Nothing was deleted.'; exit 1 }
    }
    docker compose down -v
    if ($LASTEXITCODE -ne 0) { throw "docker compose down -v failed (exit $LASTEXITCODE)" }
    & "$PSScriptRoot\db-up.ps1"
}
finally { Pop-Location }
