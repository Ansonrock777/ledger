<#
.SYNOPSIS
  Starts (or stops with -Down) a throwaway API stack for the review UI and its end-to-end test.

.DESCRIPTION
  - Postgres in its own container "ledger-e2e-db" on port 5434 (removed when stopped). Never the
    Compose dev database, never .env: every password here is a fixed TEST value for this
    throwaway database only.
  - The packaged API jar on port 8080 with the "demo" profile: demo users (asha, ravi = USER,
    staff = STAFF) and the generated reconciliation scenario (M7.3).
  - Uploads the demo statement and runs a reconciliation, so the UI has breaks to show.
  Then run the UI:  cd review-ui; npm run dev   and sign in as staff / e2e-staff-pw.
  Build the jar first:  cd ledger-api; .\mvnw.cmd verify

.EXAMPLE
  scripts\review-stack.ps1
  scripts\review-stack.ps1 -Down
#>
param([switch]$Down)

$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$container = 'ledger-e2e-db'
$pidFile = Join-Path $root 'ledger-api\target\review-stack.pid'

# Test-only values for the throwaway database (not secrets; see the description above).
$ownerPassword = 'e2e-owner-pw'
$appPassword = 'e2e-app-pw'
$userPassword = 'e2e-user-pw'
$staffPassword = 'e2e-staff-pw'

if ($Down) {
    if (Test-Path $pidFile) {
        $apiPid = Get-Content $pidFile
        # The pid file can outlive the process (reboot, crash); only stop it if it is still our java.
        $p = Get-Process -Id $apiPid -ErrorAction SilentlyContinue
        if ($p -and $p.ProcessName -eq 'java') {
            Stop-Process -Id $apiPid
            Write-Host "API stopped (pid $apiPid)."
        }
        Remove-Item $pidFile
    }
    $ErrorActionPreference = 'Continue' # no container is fine: nothing to stop
    docker stop $container 2>&1 | Out-Null
    Write-Host "Database container stopped and removed."
    return
}

# Another server on 8080 (a dev API on the Compose database) would answer the health check below.
if (Get-NetTCPConnection -LocalPort 8080 -State Listen -ErrorAction SilentlyContinue) {
    throw 'Port 8080 is already in use (a dev API?). Stop it first.'
}

$jar = Get-ChildItem (Join-Path $root 'ledger-api\target') -Filter 'ledger-api-*.jar' -ErrorAction SilentlyContinue |
    Where-Object { $_.Name -notlike '*.original' } | Select-Object -First 1
if (-not $jar) { throw 'No API jar found. Run: cd ledger-api; .\mvnw.cmd verify' }

$image = (Select-String -Path (Join-Path $root 'docker-compose.yml') -Pattern '^\s*image:\s*(postgres:\S+)').Matches[0].Groups[1].Value
docker run -d --rm --name $container -p 5434:5432 `
    -e POSTGRES_USER=ledger_owner -e "POSTGRES_PASSWORD=$ownerPassword" -e POSTGRES_DB=ledger `
    -e "LEDGER_APP_PASSWORD=$appPassword" `
    -v "$(Join-Path $root 'db\init'):/docker-entrypoint-initdb.d:ro" $image | Out-Null

# The init scripts run on a socket-only server first; wait for the real one on TCP.
$ready = $false
for ($i = 0; $i -lt 60 -and -not $ready; $i++) {
    Start-Sleep -Seconds 1
    # "Connection refused" on stderr is expected while it starts; do not let it stop the script.
    $ErrorActionPreference = 'Continue'
    docker exec -e "PGPASSWORD=$ownerPassword" $container psql -h localhost -U ledger_owner -d ledger -c 'select 1' 2>&1 | Out-Null
    $ready = ($LASTEXITCODE -eq 0)
    $ErrorActionPreference = 'Stop'
}
if (-not $ready) { throw 'Database did not start in 60 s.' }

# An empty working directory, so the app's optional .env import can never find the dev file.
$work = New-Item -ItemType Directory -Force (Join-Path $root 'ledger-api\target\review-stack')
$demoDir = Join-Path $work 'demo-data'
# Run a COPY of the jar: Windows locks a running jar, and the next `mvnw verify` could not rebuild it.
$runJar = Copy-Item $jar.FullName (Join-Path $work 'app.jar') -Force -PassThru
$apiArgs = @(
    '-Duser.timezone=UTC',
    "-Djdk.net.unixdomain.tmpdir=$($work.FullName)",
    '-jar', $runJar.FullName,
    '--server.port=8080',
    '--spring.profiles.active=demo',
    '--spring.datasource.url=jdbc:postgresql://localhost:5434/ledger',
    '--spring.datasource.username=ledger_app',
    "--spring.datasource.password=$appPassword",
    '--spring.flyway.user=ledger_owner',
    "--spring.flyway.password=$ownerPassword",
    "--ledger.seed.user-password=$userPassword",
    "--ledger.seed.staff-password=$staffPassword",
    "--ledger.demo.dir=$demoDir"
)
# Windows PowerShell joins -ArgumentList without quoting: quote anything with a space.
$quoted = $apiArgs | ForEach-Object { if ($_ -match ' ') { '"' + $_ + '"' } else { $_ } }
$api = Start-Process java -ArgumentList $quoted -WorkingDirectory $work -PassThru -WindowStyle Hidden `
    -RedirectStandardOutput (Join-Path $work 'api.log') -RedirectStandardError (Join-Path $work 'api.err.log')
Set-Content $pidFile $api.Id

$healthy = $false
for ($i = 0; $i -lt 90 -and -not $healthy; $i++) {
    Start-Sleep -Seconds 1
    if ($api.HasExited) { throw "The API exited during start-up; see $work\api.log and api.err.log" }
    try { $healthy = (Invoke-RestMethod -TimeoutSec 2 http://localhost:8080/actuator/health).status -eq 'UP' } catch { }
}
if (-not $healthy) { throw "API did not become healthy; see $work\api.log" }

$csv = Get-ChildItem $demoDir -Recurse -Filter statement.csv | Select-Object -First 1
$upload = curl.exe -sf -u "staff:$staffPassword" -F "file=@$($csv.FullName);type=text/csv" http://localhost:8080/statements | ConvertFrom-Json
if (-not $upload.id) { throw 'Statement upload failed.' }
# Body from a file: Windows PowerShell strips the quotes from JSON passed as a native argument.
$bodyFile = Join-Path $work 'reconcile.json'
Set-Content -Path $bodyFile -Value (@{ statementId = $upload.id } | ConvertTo-Json -Compress) -Encoding ascii
$run = curl.exe -sf -u "staff:$staffPassword" -H 'Content-Type: application/json' --data-binary "@$bodyFile" http://localhost:8080/reconciliations | ConvertFrom-Json
Write-Host "Stack up: API http://localhost:8080 (pid $($api.Id)), statement $($upload.id), run $($run.runId):"
Write-Host "  matched $($run.matched), suggested $($run.suggested), breaks $($run.breaks)."
Write-Host "Sign in to the UI as staff / $staffPassword. Stop with: scripts\review-stack.ps1 -Down"
