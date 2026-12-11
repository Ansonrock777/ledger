# Opens psql inside the Postgres container as the owner or the app role.
# Plain command it wraps: docker compose exec -e PGPASSWORD=... postgres psql -h postgres -U <user> -d <db>
# The password goes to the container process as an env var and is never printed.
param(
    [ValidateSet('owner', 'app')][string]$As = 'owner',
    [Parameter(ValueFromRemainingArguments)]$Rest
)
$ErrorActionPreference = 'Stop'
Push-Location "$PSScriptRoot\.."
try {
    if (-not (Test-Path .env)) { throw 'Missing .env: copy .env.example to .env and set real passwords' }
    $cfg = @{}
    foreach ($line in Get-Content .env) {
        if ($line -match '^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=\s*(.*?)\s*$') { $cfg[$Matches[1]] = $Matches[2] }
    }
    if ($As -eq 'app') { $user = 'ledger_app'; $pw = $cfg['LEDGER_APP_PASSWORD'] }
    else { $user = $cfg['POSTGRES_USER']; $pw = $cfg['POSTGRES_PASSWORD'] }
    if (-not $user -or -not $pw -or -not $cfg['POSTGRES_DB']) { throw 'Missing POSTGRES_DB / user / password values in .env' }

    if ($null -eq $Rest) { $Rest = @() }  # splatting $null would pass one empty arg in PS 5.1
    # -h postgres connects over the container's network address, which the image guards with a password rule.
    # (Unix socket and localhost are 'trust' inside the image, so they would never check the password.)
    docker compose exec -e "PGPASSWORD=$pw" postgres psql -h postgres -U $user -d $cfg['POSTGRES_DB'] @Rest
    if ($LASTEXITCODE -ne 0) { throw "psql failed (exit $LASTEXITCODE)" }
}
finally { Pop-Location }
