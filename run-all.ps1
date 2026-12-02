$ErrorActionPreference = "Stop"

$composeFile = Join-Path $PSScriptRoot "docker-compose.yml"
$envFile = Join-Path $PSScriptRoot ".env"
$projectName = "myf_perfumes_sistema_final_2026"
$frontendPort = 5501
$gatewayHostPort = 8088
if (Test-Path -LiteralPath $envFile) {
    foreach ($line in Get-Content -LiteralPath $envFile) {
        if ($line -match '^FRONTEND_HOST_PORT=(\d+)$') { $frontendPort = [int]$Matches[1] }
        if ($line -match '^GATEWAY_HOST_PORT=(\d+)$') { $gatewayHostPort = [int]$Matches[1] }
    }
}
$docker = Get-Command docker -ErrorAction SilentlyContinue

if (-not $docker) {
    throw "Docker CLI was not found. Install Docker Desktop and retry."
}
if (-not (Test-Path -LiteralPath $envFile)) {
    throw "Missing $envFile. Create it from .env.example, then set the local credentials."
}
& $docker.Source info *> $null
if ($LASTEXITCODE -ne 0) {
    throw "Docker Desktop is not running. Start it and retry."
}

$composeArgs = @(
    "compose", "--parallel", "1", "--project-name", $projectName,
    "--file", $composeFile,
    "--env-file", $envFile
)

& $docker.Source @composeArgs config --quiet
if ($LASTEXITCODE -ne 0) {
    throw "Docker Compose configuration is invalid. Review .env and docker-compose.yml."
}

Write-Host "Building and starting the outer MYF Perfumes stack..." -ForegroundColor Cyan
# These one-shot containers must be rerun after a failed schema initialization.
# Removing only their containers leaves all SQL Server containers and volumes intact.
$previousErrorActionPreference = $ErrorActionPreference
try {
    # Windows PowerShell 5 treats native stderr as NativeCommandError when the
    # global preference is Stop, even for routine Docker status messages.
    $ErrorActionPreference = "Continue"
    & $docker.Source @composeArgs rm --stop --force db-init-auth db-init-product db-init-inventory db-init-sales db-init-alert db-init-report 2>&1 | Out-Null
    $removeExitCode = $LASTEXITCODE
} finally {
    $ErrorActionPreference = $previousErrorActionPreference
}
if ($removeExitCode -ne 0) {
    throw "Could not refresh database initialization containers. Review Docker Compose state."
}
& $docker.Source @composeArgs up -d --build --remove-orphans
if ($LASTEXITCODE -ne 0) {
    Write-Warning "Docker Compose failed. Current container state:"
    & $docker.Source @composeArgs ps -a
    Write-Warning "Recent database initialization logs:"
    & $docker.Source @composeArgs logs --no-color --tail 100 db-init-auth db-init-product db-init-inventory db-init-sales db-init-alert db-init-report
    throw "Could not start the MYF Perfumes stack. Review the container state and initialization logs above."
}

Write-Host "Waiting for the Gateway and frontend to answer..." -ForegroundColor Cyan
$deadline = (Get-Date).AddMinutes(3)
$gatewayReady = $false
$frontendReady = $false
$authReady = $false
$productReady = $false
while ((Get-Date) -lt $deadline -and (-not $gatewayReady -or -not $frontendReady -or -not $authReady -or -not $productReady)) {
    try {
        $gatewayResponse = Invoke-WebRequest -Uri "http://localhost:$gatewayHostPort/actuator/health" -TimeoutSec 4 -UseBasicParsing
        $gatewayReady = $gatewayResponse.StatusCode -eq 200
    } catch { $gatewayReady = $false }
    try {
        $frontendResponse = Invoke-WebRequest -Uri "http://localhost:$frontendPort/index.html" -TimeoutSec 4 -UseBasicParsing
        $frontendReady = $frontendResponse.StatusCode -eq 200
    } catch { $frontendReady = $false }
    try {
        $productResponse = Invoke-WebRequest -Uri "http://localhost:$gatewayHostPort/api/productos" -TimeoutSec 4 -UseBasicParsing
        $productReady = $productResponse.StatusCode -eq 200
    } catch { $productReady = $false }
    try {
        $null = Invoke-WebRequest -Uri "http://localhost:$gatewayHostPort/api/auth/login/admin" -Method Post -ContentType "application/json" -Body "{}" -TimeoutSec 4 -UseBasicParsing
        $authReady = $true
    } catch {
        $authStatus = $_.Exception.Response.StatusCode.value__
        $authReady = $null -ne $authStatus -and $authStatus -lt 500
    }
    if (-not $gatewayReady -or -not $frontendReady -or -not $authReady -or -not $productReady) { Start-Sleep -Seconds 3 }
}
if (-not $gatewayReady -or -not $frontendReady -or -not $authReady -or -not $productReady) {
    Write-Warning "The stack is incomplete. Gateway=$gatewayReady Frontend=$frontendReady Auth=$authReady Product=$productReady. Recent backend logs:"
    & $docker.Source @composeArgs logs --tail 80 auth product gateway
    throw "One or more application services are unavailable. Fix the logs above, then run .\run-all.ps1 again."
}

Write-Host "MYF Perfumes is ready." -ForegroundColor Green
Write-Host "Storefront:     http://localhost:$frontendPort/index.html" -ForegroundColor Cyan
Write-Host "Administrator:  http://localhost:$frontendPort/admin.html" -ForegroundColor Cyan
Write-Host "API / Swagger:  http://localhost:$gatewayHostPort/swagger-ui.html" -ForegroundColor Cyan
Write-Host "SQL Server uses persistent volumes; do not use 'down -v'." -ForegroundColor Yellow
