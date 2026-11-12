function Test-NacosReady {
  param([string]$Address)
  try {
    $response = Invoke-WebRequest -Uri "$Address/v1/console/health/readiness" -UseBasicParsing -TimeoutSec 2
    return $response.StatusCode -eq 200
  } catch { return $false }
}

function Start-LocalNacosProcess {
  param([string]$NacosHome, [string]$JavaPath, [string]$Logs)
  $arguments = @('-Xms256m', '-Xmx512m', '-Dnacos.standalone=true',
    "`"-Dnacos.home=$NacosHome`"", "`"-Dloader.path=$NacosHome/plugins`"",
    '-jar', "`"$NacosHome/target/nacos-server.jar`"",
    "`"--spring.config.additional-location=file:$NacosHome/conf/`"",
    "`"--logging.config=$NacosHome/conf/nacos-logback.xml`""
  )
  Start-Process -FilePath $JavaPath -ArgumentList $arguments -WorkingDirectory $NacosHome -WindowStyle Hidden -PassThru -RedirectStandardOutput "$Logs/nacos.out.log" -RedirectStandardError "$Logs/nacos.err.log"
}

function Start-NacosIfNeeded {
  param([string]$Root, [string]$JavaPath, [string]$Logs, [int]$Attempts = 45)
  if ([string]::IsNullOrWhiteSpace($env:NACOS_SERVER_ADDR)) { $env:NACOS_SERVER_ADDR = 'http://127.0.0.1:8848/nacos' }
  $env:NACOS_SERVER_ADDR = $env:NACOS_SERVER_ADDR.TrimEnd('/')
  $address = $env:NACOS_SERVER_ADDR
  if (Test-NacosReady $address) { Write-Host "[Nacos] Reusing ready server: $address"; return }
  $uri = [Uri]$address
  if ($uri.Host -notin @('localhost', '127.0.0.1') -or $uri.Port -ne 8848) {
    throw "Nacos is unavailable at $address. Start the configured server first."
  }
  $candidates = @($env:NACOS_HOME, (Join-Path $Root 'runtime/nacos'), (Join-Path (Split-Path $Root -Parent) 'nacos-local/nacos'))
  $nacosHome = $candidates | Where-Object { $_ -and (Test-Path -LiteralPath (Join-Path $_ 'target/nacos-server.jar')) } | Select-Object -First 1
  if (-not $nacosHome) { throw 'Nacos not found. Set NACOS_HOME or place Nacos under runtime/nacos.' }
  $process = $null
  if (Test-PortFree 8848) {
    if (-not $JavaPath) { throw 'Java is required to start Nacos.' }
    Write-Host "[Nacos] Starting standalone server from $nacosHome ..."
    $process = Start-LocalNacosProcess $nacosHome $JavaPath $Logs
  } else { Write-Host '[Nacos] Port 8848 is occupied; waiting for readiness without starting a duplicate.' }
  for ($attempt = 0; $attempt -lt $Attempts; $attempt++) {
    if (Test-NacosReady $address) { Write-Host "[Nacos] Ready. Console: $address"; return }
    if ($process -and $process.HasExited) { throw "Nacos exited. Check $Logs/nacos.err.log and $nacosHome/logs/nacos.log" }
    Start-Sleep -Milliseconds 1000
  }
  throw "Nacos did not become ready at $address. Check its terminal and $nacosHome/logs/nacos.log. Project startup stopped."
}

function Test-NacosProjectInstance {
  param([int]$Port, [string]$Service = 'zlink-intent-collaboration')
  try {
    $instances = Invoke-RestMethod -Uri "$env:NACOS_SERVER_ADDR/v1/ns/instance/list?serviceName=$Service&groupName=DEFAULT_GROUP" -TimeoutSec 2
    return @($instances.hosts | Where-Object { $_.ip -eq '127.0.0.1' -and $_.port -eq $Port -and $_.healthy -and $_.enabled }).Count -gt 0
  } catch { return $false }
}

function Wait-NacosProjectRegistration {
  param([int]$Port, [int]$Attempts = 20)
  for ($attempt = 0; $attempt -lt $Attempts; $attempt++) {
    if (Test-NacosProjectInstance $Port) { Write-Host "[Nacos] Registered and healthy: zlink-intent-collaboration / 127.0.0.1:$Port"; return }
    Start-Sleep -Milliseconds 1000
  }
  throw "Project API is running, but Nacos registration is not healthy on port $Port. Check API logs."
}
