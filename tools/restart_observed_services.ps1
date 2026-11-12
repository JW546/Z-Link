$ErrorActionPreference='Stop'
$taskRoot=(Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '..')).Path
. (Join-Path $PSScriptRoot 'observability_deployment.ps1')
. (Join-Path $PSScriptRoot 'nacos_deployment.ps1')
. (Join-Path $PSScriptRoot 'distributed_deployment.ps1')
$taskJava=Join-Path $taskRoot 'runtime/jdk/bin/java.exe'
$taskCp=@((Join-Path $taskRoot 'build-classes'),(Join-Path $taskRoot 'generated-src'),(Join-Path $taskRoot 'lib/*')) -join ';'
$taskLogs=Join-Path $taskRoot 'artifacts/observability-logs'
Push-Location $taskRoot
try {
 $taskSources=@('server/FrontendApiServer.java','server/TrafficGovernance.java','server/RequestTracing.java','server/ServiceRouting.java','server/RemoteModules.java','server/ModuleServices.java','simulation/SceneTopicEvidence.java','simulation/VirtualTrafficWorld.java','simulation/VirtualRoadNetwork.java','simulation/VirtualTrafficSimulationService.java') | ForEach-Object {Join-Path $taskRoot "source/$_"}
 & (Join-Path (Split-Path $taskJava -Parent) 'javac.exe') -encoding UTF-8 -sourcepath (Join-Path $taskRoot 'source') -cp $taskCp -d (Join-Path $taskRoot 'build-classes') @taskSources
 if($LASTEXITCODE -ne 0){throw 'Compilation failed. Existing services untouched.'}
 Start-Observability -Root $taskRoot -JavaPath $taskJava
 $env:NACOS_SERVER_ADDR='http://127.0.0.1:8848/nacos'
 $taskConfig=Get-Content -LiteralPath (Join-Path $taskRoot 'frontend/amap.config.json') -Raw | ConvertFrom-Json
 if($taskConfig.webServiceKey){$env:AMAP_API_KEY=$taskConfig.webServiceKey}else{$env:AMAP_API_KEY=$taskConfig.webKey}
 $taskRolePattern='gateway|navigation|simulation|intent|communication|device-state|planning|explanation|evaluation'
 $taskProcesses=@(Get-CimInstance Win32_Process -Filter "Name='java.exe'" | Where-Object {$_.CommandLine -match "server\.FrontendApiServer\s+\d+\s+($taskRolePattern)(?:\s|$)" -and $_.CommandLine.Contains((Join-Path $taskRoot 'build-classes'))})
 if($taskProcesses.Count -lt 3){throw 'Expected running workspace services; run run.bat first.'}
 foreach($taskOld in $taskProcesses){
  if($taskOld.CommandLine -notmatch "server\.FrontendApiServer\s+(\d+)\s+($taskRolePattern)"){throw 'Unrecognized service arguments'}
  $taskPort=[int]$Matches[1];$taskRole=$Matches[2]
  $taskService=if($taskRole -eq 'gateway'){'zlink-intent-collaboration'}else{"zlink-$taskRole"}
  Stop-Process -Id $taskOld.ProcessId
  Wait-Process -Id $taskOld.ProcessId -Timeout 10 -ErrorAction SilentlyContinue
  $taskArgs=@(Get-ObservabilityJvmArgs -Root $taskRoot -Service $taskService)+@('-Xms32m','-Xmx384m','-Dfile.encoding=UTF-8','-cp',"`"$taskCp`"",'server.FrontendApiServer',"$taskPort",$taskRole)
  $taskNew=Start-Process -FilePath $taskJava -ArgumentList $taskArgs -WorkingDirectory $taskRoot -WindowStyle Hidden -PassThru -RedirectStandardOutput (Join-Path $taskLogs "$taskRole.out.log") -RedirectStandardError (Join-Path $taskLogs "$taskRole.err.log")
  $taskReady=$false
  for($i=0;$i -lt 50;$i++){
   Start-Sleep -Milliseconds 500
   try{$health=Invoke-RestMethod "http://127.0.0.1:$taskPort/api/health" -TimeoutSec 2;if($health.skywalkingAgent -and $health.governance.sentinel){$taskReady=$true;break}}catch{}
   if($taskNew.HasExited){break}
  }
  if(-not $taskReady){throw "Service failed: $taskRole. See $taskLogs"}
  Write-Host "Enabled Sentinel and SkyWalking: $taskService on port $taskPort"
 }
 # Start any newly introduced business modules after upgrading existing processes.
 $repoRoot=$taskRoot;$logDir=$taskLogs
 function Find-FreePort([int]$PreferredPort){for($p=$PreferredPort;$p -lt $PreferredPort+50;$p++){ $listener=[System.Net.Sockets.TcpListener]::new([System.Net.IPAddress]::Loopback,$p);try{$listener.Start();return $p}catch{}finally{$listener.Stop()}};throw 'No free service port'}
 Start-DistributedWorkers -JavaPath $taskJava
}finally{Pop-Location}
