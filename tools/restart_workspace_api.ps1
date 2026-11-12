$ErrorActionPreference = 'Stop'
$taskRoot = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '..')).Path
$env:NACOS_SERVER_ADDR='http://127.0.0.1:8848/nacos'
$servers = @(Get-CimInstance Win32_Process -Filter "Name='java.exe'" | Where-Object {
  $_.CommandLine -match 'server\.FrontendApiServer\s+\d+' -and
  $_.CommandLine.Contains((Join-Path $taskRoot 'build-classes'))
})
if ($servers.Count -eq 0) { throw 'No API process with this workspace classpath found; no process stopped.' }
$config = Get-Content -LiteralPath (Join-Path $taskRoot 'frontend/amap.config.json') -Raw | ConvertFrom-Json
$serviceKey = $config.webServiceKey
if ([string]::IsNullOrWhiteSpace($serviceKey)) { $serviceKey = $config.webKey }
if (-not [string]::IsNullOrWhiteSpace($serviceKey)) { $env:AMAP_API_KEY = $serviceKey }
$taskLogs = Join-Path $taskRoot 'artifacts/restarted-api'
New-Item -ItemType Directory -Force -Path $taskLogs | Out-Null
foreach ($server in $servers) {
  if ($server.CommandLine -notmatch '^\s*(?:"[^"]+"|\S+)\s+(.+)$') { throw 'Cannot preserve API arguments.' }
  $taskArgs = $Matches[1]
  if ($taskArgs -notmatch 'server\.FrontendApiServer\s+(\d+)') { throw 'Cannot determine API port.' }
  $taskPort = $Matches[1]
  $taskExe = $server.ExecutablePath
  if (-not (Test-Path -LiteralPath $taskExe)) { throw 'API executable unavailable.' }
  Stop-Process -Id $server.ProcessId
  $newServer = Start-Process -FilePath $taskExe -ArgumentList $taskArgs -WorkingDirectory $taskRoot -WindowStyle Hidden -PassThru -RedirectStandardOutput (Join-Path $taskLogs "$taskPort.out.log") -RedirectStandardError (Join-Path $taskLogs "$taskPort.err.log")
  Write-Output "Restarted workspace API on port $taskPort (process $($newServer.Id))."
}
