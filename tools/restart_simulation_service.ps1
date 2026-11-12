$ErrorActionPreference = 'Stop'
$taskRoot = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '..')).Path
. (Join-Path $PSScriptRoot 'observability_deployment.ps1')
$taskClasses = Join-Path $taskRoot 'build-classes'
$taskWorkers = @(Get-CimInstance Win32_Process -Filter "Name='java.exe'" | Where-Object {
    $_.CommandLine -match 'server\.FrontendApiServer\s+\d+\s+simulation(?:\s|$)' -and
    $_.CommandLine.Contains($taskClasses)
})
if ($taskWorkers.Count -ne 1) { throw 'Expected one simulation service in this workspace. Start run.bat first.' }
$taskWorker = $taskWorkers[0]
if ($taskWorker.CommandLine -notmatch 'server\.FrontendApiServer\s+(\d+)\s+simulation') { throw 'Cannot determine simulation port.' }
$taskPort = [int]$Matches[1]
$taskJava = $taskWorker.ExecutablePath
$taskCompiler = Join-Path (Split-Path $taskJava -Parent) 'javac.exe'
if (-not (Test-Path -LiteralPath $taskCompiler)) { throw 'The running service needs a JDK with javac.' }
$taskClasspath = @($taskClasses,(Join-Path $taskRoot 'generated-src'),(Join-Path $taskRoot 'lib/*')) -join ';'
Push-Location $taskRoot
try {
    $taskSources = @('server/FrontendApiServer.java','simulation/VirtualTrafficSimulationService.java','simulation/VirtualTrafficWorld.java','simulation/VirtualRoadNetwork.java','simulation/SceneTopicEvidence.java') | ForEach-Object { Join-Path $taskRoot "source/$_" }
    & $taskCompiler -encoding UTF-8 -sourcepath (Join-Path $taskRoot 'source') -cp $taskClasspath -d $taskClasses @taskSources
    if ($LASTEXITCODE -ne 0) { throw 'Compilation failed; the running service has not been stopped.' }
    $taskHealth = Invoke-RestMethod "http://127.0.0.1:$taskPort/api/health" -TimeoutSec 3
    if ($taskHealth.serviceRole -ne 'simulation') { throw 'Port does not belong to the simulation role.' }
    $env:NACOS_SERVER_ADDR = 'http://127.0.0.1:8848/nacos'
    $taskLogs = Join-Path $taskRoot 'artifacts/frontend-logs'
    New-Item -ItemType Directory -Force -Path $taskLogs | Out-Null
    Stop-Process -Id $taskWorker.ProcessId
    Wait-Process -Id $taskWorker.ProcessId -Timeout 10 -ErrorAction SilentlyContinue
    $taskArguments=@(Get-ObservabilityJvmArgs -Root $taskRoot -Service 'zlink-simulation')+@('-Dfile.encoding=UTF-8','-cp',"`"$taskClasspath`"",'server.FrontendApiServer',"$taskPort",'simulation')
    $taskStarted = Start-Process -FilePath $taskJava -ArgumentList $taskArguments -WorkingDirectory $taskRoot -WindowStyle Hidden -PassThru -RedirectStandardOutput (Join-Path $taskLogs 'simulation-route-fix.log') -RedirectStandardError (Join-Path $taskLogs 'simulation-route-fix.err.log')
    for ($taskAttempt=0; $taskAttempt -lt 20; $taskAttempt++) {
        Start-Sleep -Milliseconds 500
        try {
            $taskReady = Invoke-RestMethod "http://127.0.0.1:$taskPort/api/health" -TimeoutSec 2
            if ($taskReady.serviceRole -eq 'simulation' -and $taskReady.pid -eq $taskStarted.Id) {
                Write-Host 'Simulation updated. Refresh the browser and load the task again.'
                exit 0
            }
        } catch { }
    }
    throw 'Simulation did not become ready. See artifacts/frontend-logs/simulation-route-fix.err.log.'
} finally { Pop-Location }
