$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'nacos_deployment.ps1')
$previousAddress = $env:NACOS_SERVER_ADDR
$previousHome = $env:NACOS_HOME
try {
  $env:NACOS_SERVER_ADDR = 'http://127.0.0.1:8848/nacos'
  $env:NACOS_HOME = 'fixture-nacos'
  $script:launched = 0
  $script:ready = $true
  $script:free = $true
  function Test-NacosReady { param($Address) return $script:ready }
  function Test-PortFree { param($Port) return $script:free }
  function Test-Path { param($LiteralPath) return $true }
  function Start-Sleep { param($Milliseconds) }
  function Start-LocalNacosProcess { param($NacosHome,$JavaPath,$Logs) $script:launched++; $script:ready=$true; return [pscustomobject]@{HasExited=$false} }
  Start-NacosIfNeeded -Root $PSScriptRoot -JavaPath 'fixture-java' -Logs $PSScriptRoot -Attempts 1
  if ($script:launched -ne 0) { throw 'Ready Nacos was started twice.' }
  $script:ready = $false
  Start-NacosIfNeeded -Root $PSScriptRoot -JavaPath 'fixture-java' -Logs $PSScriptRoot -Attempts 1
  if ($script:launched -ne 1) { throw 'Cold start did not launch Nacos.' }
  $script:ready=$false; $script:free=$false
  $failed=$false
  try { Start-NacosIfNeeded -Root $PSScriptRoot -JavaPath 'fixture-java' -Logs $PSScriptRoot -Attempts 1 } catch { $failed=$true }
  if (-not $failed -or $script:launched -ne 1) { throw 'Unresponsive occupied port should fail without duplicate launch.' }
  $script:healthy=$false
  function Invoke-RestMethod { param($Uri,$TimeoutSec) return @{hosts=@(@{ip='127.0.0.1';port=8080;healthy=$script:healthy;enabled=$true})} }
  if (Test-NacosProjectInstance 8080) { throw 'Unhealthy registration accepted.' }
  $script:healthy=$true
  if (-not (Test-NacosProjectInstance 8080)) { throw 'Healthy registration rejected.' }
  if (Test-NacosProjectInstance 8081) { throw 'Wrong API port accepted.' }
  Wait-NacosProjectRegistration -Port 8080 -Attempts 1
  $failed=$false
  try { Wait-NacosProjectRegistration -Port 8081 -Attempts 1 } catch { $failed=$true }
  if (-not $failed) { throw 'Missing registration should fail deployment.' }
  foreach($path in @((Join-Path $PSScriptRoot 'start_platform.ps1'),(Join-Path $PSScriptRoot 'nacos_deployment.ps1'),(Join-Path $PSScriptRoot 'distributed_deployment.ps1'))) {
    $tokens=$null; $errors=$null
    [void][System.Management.Automation.Language.Parser]::ParseFile($path,[ref]$tokens,[ref]$errors)
    if($errors.Count) { throw ($errors | Out-String) }
  }
  Write-Output 'PASS Nacos reuse, cold start, occupied port, health/port validation, registration timeout and script parsing.'
} finally { $env:NACOS_SERVER_ADDR=$previousAddress; $env:NACOS_HOME=$previousHome }
