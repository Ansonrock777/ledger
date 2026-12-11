# Opens psql inside the Postgres container as the owner or the app role.
# Plain command it wraps: docker compose exec -e PGPASSWORD postgres psql -h postgres -U <user> -d <db>
# Usage: scripts/db-psql.ps1 [-As owner|app] [psql args, e.g. -c "select 1" or -tA -c "..."]
# Extra args pass straight to psql (a simple script, so PowerShell does not eat -d or -v).
# The password travels in an environment variable, never on a command line, and is never printed.
param([ValidateSet('owner', 'app')][string]$As = 'owner')
Push-Location "$PSScriptRoot\.." -ErrorAction Stop
try {
    . "$PSScriptRoot\_env.ps1"
    $cfg = Read-DotEnv
    if ($As -eq 'app') { $user = 'ledger_app'; $pw = $cfg['LEDGER_APP_PASSWORD'] }
    else { $user = $cfg['POSTGRES_USER']; $pw = $cfg['POSTGRES_PASSWORD'] }
    if (-not $user -or -not $pw) { throw 'Missing user or password values in .env' }

    $env:PGPASSWORD = $pw
    # -h postgres connects over the container's network address, which the image guards with a password rule.
    # (Unix socket and localhost are 'trust' inside the image, so they would never check the password.)
    # ON_ERROR_STOP makes a failing statement in a -f script end psql with a non-zero exit code.
    docker compose exec -e PGPASSWORD postgres psql -v ON_ERROR_STOP=1 -h postgres -U $user -d $cfg['POSTGRES_DB'] @args
    $code = $LASTEXITCODE
    if ($code -eq 2) { throw 'psql could not connect (exit 2). If you changed a password in .env after the volume was created, the database still has the old one: change it with ALTER ROLE or run scripts/db-reset.ps1' }
    if ($code -ne 0) { throw "psql failed (exit $code)" }
}
finally {
    $env:PGPASSWORD = $null
    Pop-Location
}
