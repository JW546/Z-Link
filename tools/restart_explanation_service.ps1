$ErrorActionPreference='Stop'
$taskRoot=(Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '..')).Path
. (Join-Path $PSScriptRoot 'observability_deployment.ps1')
$taskOld=@(Get-CimInstance Win32_Process -Filter "Name='java.exe'" | Where-Object {$_.CommandLine -match 'server\.FrontendApiServer\s+(\d+)\s+explanation(?:\s|$)' -and $_.CommandLine.Contains((Join-Path $taskRoot 'build-classes'))})
if($taskOld.Count -ne 1){throw 'Expected exactly one explanation service in this workspace.'}
if($taskOld[0].CommandLine -notmatch 'server\.FrontendApiServer\s+(\d+)\s+explanation'){throw 'Unrecognized explanation process.'}
$taskPort=[int]$Matches[1]
$taskJava=$taskOld[0].ExecutablePath
$taskClasspath=@((Join-Path $taskRoot 'build-classes'),(Join-Path $taskRoot 'generated-src'),(Join-Path $taskRoot 'lib/*')) -join ';'
Push-Location $taskRoot
try {
 & (Join-Path (Split-Path $taskJava -Parent) 'javac.exe') -encoding UTF-8 -sourcepath (Join-Path $taskRoot 'source') -cp $taskClasspath -d (Join-Path $taskRoot 'build-classes') (Join-Path $taskRoot 'source/server/ModuleServices.java')
 if($LASTEXITCODE -ne 0){throw 'Compilation failed; service was not stopped.'}
 # The exact workspace classpath, role and PID were checked above; a memory-starved process may not answer health checks.
 $env:NACOS_SERVER_ADDR='http://127.0.0.1:8848/nacos'
 $taskLogs=Join-Path $taskRoot 'artifacts/observability-logs'
 New-Item -ItemType Directory -Force -Path $taskLogs | Out-Null
 Stop-Process -Id $taskOld[0].ProcessId
 Wait-Process -Id $taskOld[0].ProcessId -Timeout 10 -ErrorAction SilentlyContinue
 $taskArgs=@(Get-ObservabilityJvmArgs -Root $taskRoot -Service 'zlink-explanation')+@('-Xms32m','-Xmx384m','-Dfile.encoding=UTF-8','-cp',"`"$taskClasspath`"",'server.FrontendApiServer',"$taskPort",'explanation')
 $taskNew=Start-Process -FilePath $taskJava -ArgumentList $taskArgs -WorkingDirectory $taskRoot -WindowStyle Hidden -PassThru -RedirectStandardOutput (Join-Path $taskLogs 'explanation-memory-fix.out.log') -RedirectStandardError (Join-Path $taskLogs 'explanation-memory-fix.err.log')
 for($attempt=0;$attempt -lt 30;$attempt++){
  Start-Sleep -Milliseconds 500
  try{$h=Invoke-RestMethod "http://127.0.0.1:$taskPort/api/health" -TimeoutSec 2;if($h.pid -eq $taskNew.Id -and $h.skywalkingAgent){Write-Host 'Explanation service updated. Refresh the scene page and retry the manual stage.';exit 0}}catch{}
 }
 throw 'Service did not become ready. See artifacts/observability-logs/explanation-memory-fix.err.log.'
}finally{Pop-Location}
