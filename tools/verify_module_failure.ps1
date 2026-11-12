$ErrorActionPreference='Stop'
$repoRoot=(Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '..')).Path
. (Join-Path $PSScriptRoot 'observability_deployment.ps1')
. (Join-Path $PSScriptRoot 'nacos_deployment.ps1')
. (Join-Path $PSScriptRoot 'distributed_deployment.ps1')
$logDir=Join-Path $repoRoot 'artifacts/observability-logs'
$env:NACOS_SERVER_ADDR='http://127.0.0.1:8848/nacos'
function Find-FreePort([int]$PreferredPort){for($p=$PreferredPort;$p -lt $PreferredPort+50;$p++){$l=[System.Net.Sockets.TcpListener]::new([System.Net.IPAddress]::Loopback,$p);try{$l.Start();return $p}catch{}finally{$l.Stop()}};throw 'No free port'}
$planning=@(Get-CimInstance Win32_Process -Filter "Name='java.exe'" | Where-Object {$_.CommandLine -match 'server\.FrontendApiServer\s+\d+\s+planning(?:\s|$)' -and $_.CommandLine.Contains((Join-Path $repoRoot 'build-classes'))})
if($planning.Count -ne 1){throw 'Expected one workspace planning process'}
$body=@{scenarioId='beibei-district';missionIntent='从西南大学到吾悦广场，优先安全'} | ConvertTo-Json
$start=Invoke-RestMethod http://127.0.0.1:8080/api/simulation/start -Method Post -ContentType 'application/json; charset=utf-8' -Body ([Text.Encoding]::UTF8.GetBytes($body)) -TimeoutSec 30
if($start.currentTick -ne 0){throw 'Expected tick zero'}
try {
 Stop-Process -Id $planning[0].ProcessId
 Wait-Process -Id $planning[0].ProcessId -Timeout 10 -ErrorAction SilentlyContinue
 $failed=$false
 try{Invoke-RestMethod http://127.0.0.1:8080/api/simulation/tick -Method Post -ContentType application/json -Body '{}' -TimeoutSec 20 | Out-Null}catch{
  $code=[int]$_.Exception.Response.StatusCode
  if($code -notin @(500,503) -or $_.ErrorDetails.Message -notmatch 'planning'){throw "Unexpected failure instead of planning unavailability: $($_.ErrorDetails.Message)"}
  $failed=$true
 }
 if(-not $failed){throw 'Unavailable module silently fell back locally'}
 $state=Invoke-RestMethod http://127.0.0.1:8080/api/simulation/state -TimeoutSec 10
 if($state.currentTick -ne 0){throw 'Unavailable dependency advanced the scene'}
 Write-Host 'PASS missing planning process fails explicitly, no local fallback and no tick advancement'
}finally{
 Start-DistributedWorkers -JavaPath (Join-Path $repoRoot 'runtime/jdk/bin/java.exe')
}
