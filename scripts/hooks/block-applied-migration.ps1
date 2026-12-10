# PreToolUse hook (Edit|Write): block edits to Flyway migrations that git already tracks.
# Exit 2 = block the tool call; stderr is shown to Claude.
$payload = [Console]::In.ReadToEnd() | ConvertFrom-Json
$path = $payload.tool_input.file_path
if (-not $path -or $path -notmatch '[\\/]db[\\/]migration[\\/]') { exit 0 }

Set-Location $env:CLAUDE_PROJECT_DIR
git ls-files --error-unmatch -- "$path" *> $null
if ($LASTEXITCODE -eq 0) {
    [Console]::Error.WriteLine("Blocked: $path is a tracked Flyway migration. Never edit an applied migration; add a new V<n>__... file instead.")
    exit 2
}
exit 0
