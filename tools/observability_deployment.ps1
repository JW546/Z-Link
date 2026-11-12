function Get-ObservabilityHome {
 param([string]$Root)
 if($env:ZLINK_OBSERVABILITY_HOME){return $env:ZLINK_OBSERVABILITY_HOME}
 Join-Path (Split-Path $Root -Parent) 'zlink-observability'
}
function Get-ObservabilityJvmArgs {
 param([string]$Root,[string]$Service)
 $agent=Join-Path (Get-ObservabilityHome $Root) 'skywalking-agent/skywalking-agent.jar'
 if(-not(Test-Path -LiteralPath $agent)){throw 'SkyWalking agent missing. Run tools/install_observability.ps1.'}
 @("-javaagent:`"$agent`"","-Dskywalking.agent.service_name=$Service",'-Dskywalking.collector.backend_service=127.0.0.1:11800',"-Dproject.name=$Service",'-Dcsp.sentinel.dashboard.server=127.0.0.1:8070','-Dcsp.sentinel.api.port=8719','-Dcsp.sentinel.heartbeat.client.ip=127.0.0.1',"-Dcsp.sentinel.log.dir=`"$(Join-Path $Root 'artifacts/sentinel-logs')`"")
}
function Assert-ServiceObservability {
 param([int]$Port)
 $status=Invoke-RestMethod "http://127.0.0.1:$Port/api/health" -TimeoutSec 3
 if(-not($status.skywalkingAgent -and $status.governance.sentinel)){throw "Existing service on $Port is not instrumented. Run tools/restart_observed_services.ps1 once."}
}
function Test-ObservabilityEndpoint {
 param([string]$Name,[int]$Port)
 try {
  if($Name -eq 'skywalking-oap'){
   $result=Invoke-RestMethod "http://127.0.0.1:$Port/graphql" -Method Post -ContentType 'application/json' -Body '{"query":"{__typename}"}' -TimeoutSec 2
   return [bool]$result.data.__typename
  }
  $result=Invoke-WebRequest "http://127.0.0.1:$Port/" -TimeoutSec 2
  if($Name -eq 'sentinel'){return $result.Content -match '<title>Sentinel Dashboard</title>'}
  return $result.Content -match '<title>Apache SkyWalking</title>'
 }catch{return $false}
}
function Start-Observability {
 param([string]$Root,[string]$JavaPath)
 $obs=Get-ObservabilityHome $Root
 $logs=Join-Path $Root 'artifacts/observability-logs'
 New-Item -ItemType Directory -Force -Path $logs | Out-Null
 $sw=Join-Path $obs 'apache-skywalking-apm-bin'
 if(-not(Test-Path -LiteralPath (Join-Path $obs 'skywalking-agent/skywalking-agent.jar'))){& (Join-Path $Root 'tools/install_observability.ps1')}
 $env:SW_STORAGE='h2';$env:SW_CORE_REST_HOST='127.0.0.1';$env:SW_CORE_GRPC_HOST='127.0.0.1'
 $env:SW_CLUSTER='standalone'
 $env:SW_SERVER_PORT='8088';$env:SW_OAP_ADDRESS='http://127.0.0.1:12800'
 foreach($component in @(
   @{name='sentinel';port=8070;args=@('-Xms64m','-Xmx256m','-Dserver.address=127.0.0.1','-Dserver.port=8070','-jar',"`"$(Join-Path $obs 'sentinel-dashboard.jar')`"")},
   @{name='skywalking-oap';port=12800;args=@('-Xms256m','-Xmx768m',"-Doap.logDir=`"$logs`"",'-cp',"`"$(Join-Path $sw 'config');$(Join-Path $sw 'oap-libs/*')`"",'org.apache.skywalking.oap.server.starter.OAPServerStartUp')},
   @{name='skywalking-ui';port=8088;args=@('-Xms64m','-Xmx256m',"-Dwebapp.logDir=`"$logs`"",'-cp',"`"$(Join-Path $sw 'webapp/skywalking-webapp.jar');$(Join-Path $sw 'webapp')`"",'org.apache.skywalking.oap.server.webapp.ApplicationStartUp')}
 )){
  $alive=Test-ObservabilityEndpoint $component.name $component.port
  if($alive){Write-Host "[Observability] Reusing listener $($component.name) port $($component.port)";continue}
  $p=Start-Process -FilePath $JavaPath -ArgumentList $component.args -WorkingDirectory $Root -WindowStyle Hidden -PassThru -RedirectStandardOutput (Join-Path $logs "$($component.name).out.log") -RedirectStandardError (Join-Path $logs "$($component.name).err.log")
  $ready=$false
  for($i=0;$i -lt 50;$i++){
   Start-Sleep -Milliseconds 500
   $ready=Test-ObservabilityEndpoint $component.name $component.port
   if($ready){break};if($p.HasExited){break}
  }
  if(-not $ready){throw "$($component.name) did not start. See $logs"}
  Write-Host "[Observability] $($component.name) listening on $($component.port)"
 }
}
