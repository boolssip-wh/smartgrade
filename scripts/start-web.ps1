param(
    [int]$Port = 5173
)

$ErrorActionPreference = "Stop"
$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
$webRoot = Join-Path $projectRoot "smartgrade-web"
$runtime = Join-Path $projectRoot ".runtime"
$logs = Join-Path $projectRoot "logs"
$pidFile = Join-Path $runtime "web-pid.json"
$vite = Join-Path $webRoot "node_modules\vite\bin\vite.js"

New-Item -ItemType Directory -Force -Path $runtime, $logs | Out-Null

if (-not (Test-Path -LiteralPath (Join-Path $webRoot "node_modules"))) {
    Push-Location $webRoot
    try {
        & npm.cmd install
        if ($LASTEXITCODE -ne 0) {
            throw "npm install failed."
        }
    } finally {
        Pop-Location
    }
}
if (-not (Test-Path -LiteralPath $vite)) {
    throw "Vite was not found at $vite. Run npm install in smartgrade-web."
}

if (Test-Path -LiteralPath $pidFile) {
    try {
        $record = Get-Content -LiteralPath $pidFile -Raw | ConvertFrom-Json
        $running = Get-Process -Id $record.pid -ErrorAction SilentlyContinue
        if ($running -and $running.ProcessName -eq "node") {
            $response = Invoke-WebRequest -Uri "http://127.0.0.1:$Port/" -UseBasicParsing -TimeoutSec 3
            if ($response.StatusCode -eq 200) {
                Write-Host "Web console is already running at http://127.0.0.1:$Port"
                exit 0
            }
        }
    } catch {
        # The tracked process is stale or the page is not ready; start a new one below.
    }
    Remove-Item -LiteralPath $pidFile -Force
}

$occupied = Get-NetTCPConnection -State Listen -LocalPort $Port -ErrorAction SilentlyContinue
if ($occupied) {
    try {
        $response = Invoke-WebRequest -Uri "http://127.0.0.1:$Port/" -UseBasicParsing -TimeoutSec 3
        if ($response.StatusCode -eq 200) {
            Write-Host "Web console is already available at http://127.0.0.1:$Port"
            exit 0
        }
    } catch {
        throw "Port $Port is already in use by PID $($occupied[0].OwningProcess)."
    }
}

$node = (Get-Command node.exe -ErrorAction Stop).Source
$process = Start-Process -FilePath $node `
    -ArgumentList @("`"$vite`"", "--host", "127.0.0.1", "--port", "$Port", "--strictPort") `
    -WorkingDirectory $webRoot `
    -RedirectStandardOutput (Join-Path $logs "web.out.log") `
    -RedirectStandardError (Join-Path $logs "web.err.log") `
    -WindowStyle Hidden `
    -PassThru

$record = [PSCustomObject]@{
    name = "web"
    pid = $process.Id
    port = $Port
    processName = "node"
    startTime = $process.StartTime.ToUniversalTime().ToString("o")
    startTimeUtcTicks = $process.StartTime.ToUniversalTime().Ticks
}
$record | ConvertTo-Json | Set-Content -LiteralPath $pidFile -Encoding UTF8

$deadline = (Get-Date).AddSeconds(45)
$ready = $false
do {
    try {
        $response = Invoke-WebRequest -Uri "http://127.0.0.1:$Port/" -UseBasicParsing -TimeoutSec 2
        $ready = $response.StatusCode -eq 200
    } catch {
        Start-Sleep -Milliseconds 500
    }
} while (-not $ready -and (Get-Date) -lt $deadline)

if (-not $ready) {
    Stop-Process -Id $process.Id -Force -ErrorAction SilentlyContinue
    throw "Web console did not become ready on port $Port within 45 seconds."
}

Write-Host "Web console started at http://127.0.0.1:$Port, PID $($process.Id)."
