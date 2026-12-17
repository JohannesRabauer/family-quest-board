# Deploys the current checkout to the family's Raspberry Pi.
# Runs the tests, builds the arm64 image, backs up the database on the Pi, swaps the image and
# waits until the app reports healthy.
# Usage (from the repo root):  .\scripts\deploy.ps1 [-SkipTests] [-PiHost pi] [-Target ~/family-quest-board]
# -PiHost is an SSH host or alias (user@host works too), -Target the stack's folder on the Pi.
# Without parameters the script uses the environment variables FQB_PI_HOST and FQB_PI_TARGET,
# and if those are not set, the SSH alias "pi" and ~/family-quest-board.
param(
    [string]$PiHost = $(if ($env:FQB_PI_HOST) { $env:FQB_PI_HOST } else { "pi" }),
    [string]$Target = $(if ($env:FQB_PI_TARGET) { $env:FQB_PI_TARGET } else { "~/family-quest-board" }),
    [switch]$SkipTests
)
$ErrorActionPreference = "Stop"
Set-Location (Split-Path $PSScriptRoot -Parent)

if (-not $SkipTests) {
    Write-Host "==> Running tests" -ForegroundColor Cyan
    & .\mvnw.cmd -B test
    if ($LASTEXITCODE -ne 0) { throw "Tests failed; nothing was deployed" }
}

& .\scripts\build-arm64.ps1
if ($LASTEXITCODE -ne 0) { throw "Build failed" }

Write-Host "==> Copying image and config to ${PiHost}:${Target}" -ForegroundColor Cyan
scp family-quest-board-arm64.tar docker-compose.yml Caddyfile "${PiHost}:${Target}/"
if ($LASTEXITCODE -ne 0) { throw "scp failed" }

# Stop the app before copying the H2 file so the backup is consistent, keep the last 5 copies.
$remote = @"
set -e
cd $Target
docker load -i family-quest-board-arm64.tar
rm family-quest-board-arm64.tar
docker compose stop app
stamp=`$(date +%Y%m%d-%H%M%S)
mkdir -p backups/predeploy
tar czf backups/predeploy/data-`$stamp.tgz data
ls -1t backups/predeploy/data-*.tgz | tail -n +6 | xargs -r rm --
docker compose up -d --no-build
docker image prune -f >/dev/null
"@
ssh $PiHost ($remote -replace "`r", "")
if ($LASTEXITCODE -ne 0) { throw "Remote deploy failed" }

Write-Host "==> Waiting for the app to become healthy (a Pi needs up to a few minutes)" -ForegroundColor Cyan
$deadline = (Get-Date).AddMinutes(5)
do {
    Start-Sleep -Seconds 10
    $health = ssh $PiHost "docker inspect -f '{{.State.Health.Status}}' family-quest-board-app-1"
    Write-Host "   $health"
} while ($health -ne "healthy" -and (Get-Date) -lt $deadline)

if ($health -ne "healthy") {
    ssh $PiHost "cd $Target && docker compose logs --tail 80 app"
    throw "App did not become healthy; see the log above"
}
Write-Host "Deployed." -ForegroundColor Green
