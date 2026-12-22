param(
    [string]$NacosHome = (Join-Path $env:USERPROFILE "ai-infra\nacos\standalone\nacos-3.3.0"),
    [string]$JavaHome = "D:\SmartGradeTools\jdk17",
    [int]$ServerPort = 8848
)

$ErrorActionPreference = "Stop"
# 定位老师提供的 Nacos Server 与 JDK；默认使用 standalone 单机模式。
$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
$startup = Join-Path $NacosHome "bin\startup.cmd"
$java = Join-Path $JavaHome "bin\java.exe"
if (-not (Test-Path -LiteralPath $startup)) { throw "Nacos startup.cmd not found: $startup" }
if (-not (Test-Path -LiteralPath $java)) { throw "JDK not found: $java" }

$listening = Test-NetConnection -ComputerName 127.0.0.1 -Port $ServerPort `
    -WarningAction SilentlyContinue
if ($listening.TcpTestSucceeded) {
    Write-Host "Nacos is already listening on $ServerPort."
    exit 0
}

# Windows 动态端口范围从 1024 开始，Nacos 3.3 的内部回环连接可能临时占用
# 8091；Seata 的事务端口固定为 8091 且不依赖 Nacos，因此先在空机上启动
# Seata 占住事务端口，再启动 Nacos，避免开机首次启动时端口冲突。
$seataListening = Test-NetConnection -ComputerName 127.0.0.1 -Port 8091 `
    -WarningAction SilentlyContinue
if (-not $seataListening.TcpTestSucceeded) {
    & (Join-Path $PSScriptRoot "start-seata-standalone.ps1")
}

$env:JAVA_HOME = $JavaHome
# 后台启动 Nacos，日志写入项目 .runtime，避免污染源码目录。
Start-Process -FilePath "cmd.exe" `
    -ArgumentList @("/c", "`"$startup`" -m standalone") `
    -WorkingDirectory $NacosHome -WindowStyle Hidden `
    -RedirectStandardOutput (Join-Path $projectRoot ".runtime\nacos-start.out.log") `
    -RedirectStandardError (Join-Path $projectRoot ".runtime\nacos-start.err.log")

$deadline = (Get-Date).AddSeconds(120)
# 轮询 8848，直到 Nacos Server 可连接。
do {
    $ready = Test-NetConnection -ComputerName 127.0.0.1 -Port $ServerPort `
        -WarningAction SilentlyContinue
    if (-not $ready.TcpTestSucceeded) { Start-Sleep -Seconds 2 }
} while (-not $ready.TcpTestSucceeded -and (Get-Date) -lt $deadline)

if (-not $ready.TcpTestSucceeded) {
    throw "Nacos did not become ready on $ServerPort."
}
Write-Host "Nacos server: http://127.0.0.1:8848"
Write-Host "Nacos console: http://127.0.0.1:8088"
