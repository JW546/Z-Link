function Test-ServiceRole {
  param([int]$Port,[string]$Role)
  try {
    $health=Invoke-RestMethod -Uri "http://127.0.0.1:$Port/api/health" -TimeoutSec 2
    return $health.ok -and $health.serviceRole -eq $Role
  } catch { return $false }
}

function Start-DistributedWorkers {
  param([string]$JavaPath)
  $compiler=Join-Path (Split-Path $JavaPath -Parent) 'javac.exe'
  if (-not (Test-Path -LiteralPath $compiler)) { throw 'A JDK with javac is required for the distributed deployment.' }
  $classpath=@((Join-Path $repoRoot 'build-classes'),(Join-Path $repoRoot 'generated-src'),(Join-Path $repoRoot 'lib/*')) -join ';'
  & $compiler -encoding UTF-8 -sourcepath (Join-Path $repoRoot 'source') -cp $classpath -d (Join-Path $repoRoot 'build-classes') (Join-Path $repoRoot 'source/server/FrontendApiServer.java')
  if ($LASTEXITCODE -ne 0) { throw 'Distributed service compilation failed.' }
  foreach($entry in @(
    @{role='intent';name='zlink-intent';port=8101},@{role='communication';name='zlink-communication';port=8102},
    @{role='device-state';name='zlink-device-state';port=8103},@{role='planning';name='zlink-planning';port=8104},
    @{role='explanation';name='zlink-explanation';port=8105},@{role='evaluation';name='zlink-evaluation';port=8106},
    @{role='navigation';name='zlink-navigation';port=8091},@{role='simulation';name='zlink-simulation';port=8092})) {
    $instances=Invoke-RestMethod -Uri "$env:NACOS_SERVER_ADDR/v1/ns/instance/list?serviceName=$($entry.name)&groupName=DEFAULT_GROUP" -TimeoutSec 3
    $existing=$instances.hosts | Where-Object { $_.ip -eq '127.0.0.1' -and $_.healthy -and $_.enabled -and (Test-ServiceRole $_.port $entry.role) } | Select-Object -First 1
    if($existing) { Assert-ServiceObservability $existing.port;Write-Host "[Services] Reusing $($entry.name) on port $($existing.port)";continue }
    $port=Find-FreePort $entry.port
    $arguments=@(Get-ObservabilityJvmArgs -Root $repoRoot -Service $entry.name)+@('-Xms32m','-Xmx384m','-Dfile.encoding=UTF-8','-cp',"`"$classpath`"",'server.FrontendApiServer',"$port",$entry.role)
    $process=Start-Process -FilePath $JavaPath -ArgumentList $arguments -WorkingDirectory $repoRoot -WindowStyle Hidden -PassThru -RedirectStandardOutput (Join-Path $logDir "$($entry.role).log") -RedirectStandardError (Join-Path $logDir "$($entry.role).err.log")
    $ready=$false
    for($i=0;$i -lt 30;$i++) {
      if((Test-ServiceRole $port $entry.role) -and (Test-NacosProjectInstance $port $entry.name)) {$ready=$true;break}
      if($process.HasExited){break}
      Start-Sleep -Milliseconds 1000
    }
    if(-not $ready) {throw "$($entry.name) failed to become ready. See $logDir/$($entry.role).err.log"}
    Write-Host "[Services] Healthy and registered: $($entry.name) port=$port pid=$($process.Id)"
  }
}
