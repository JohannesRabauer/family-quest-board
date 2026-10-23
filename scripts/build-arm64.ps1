# Builds the app and a linux/arm64 Docker image for the Raspberry Pi, saved as a tar file.
# Usage (from the repo root):  .\scripts\build-arm64.ps1 [-PiHost pi@raspberrypi.local]
param(
    [string]$PiHost = "",
    [string]$Image = "family-quest-board:latest",
    [string]$Target = "/opt/family-board"
)
$ErrorActionPreference = "Stop"

Write-Host "==> Building the application (Maven)" -ForegroundColor Cyan
& .\mvnw.cmd -B clean package -DskipTests
if ($LASTEXITCODE -ne 0) { throw "Maven build failed" }

Write-Host "==> Building $Image for linux/arm64" -ForegroundColor Cyan
docker buildx build --platform linux/arm64 -t $Image --load .
if ($LASTEXITCODE -ne 0) { throw "Docker build failed" }
docker save $Image -o family-quest-board-arm64.tar
if ($LASTEXITCODE -ne 0) { throw "docker save failed" }

if ($PiHost -ne "") {
    Write-Host "==> Copying image to $PiHost and loading it" -ForegroundColor Cyan
    scp family-quest-board-arm64.tar docker-compose.yml Caddyfile "${PiHost}:${Target}/"
    ssh $PiHost "cd $Target && docker load -i family-quest-board-arm64.tar && docker compose up -d --no-build && rm family-quest-board-arm64.tar"
} else {
    Write-Host "Done: family-quest-board-arm64.tar"
    Write-Host "Copy it to the Pi and run: docker load -i family-quest-board-arm64.tar && docker compose up -d --no-build"
}
