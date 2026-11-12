$ErrorActionPreference='Stop'
$taskRoot=(Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '..')).Path
. (Join-Path $PSScriptRoot 'observability_deployment.ps1')
$taskHome=Get-ObservabilityHome $taskRoot
New-Item -ItemType Directory -Force -Path $taskHome | Out-Null
function Get-TaskFile([string]$Url,[string]$Path){
 if(-not(Test-Path -LiteralPath $Path)){Invoke-WebRequest $Url -OutFile "$Path.part" -TimeoutSec 600;Move-Item -LiteralPath "$Path.part" -Destination $Path}
}
$taskMaven='https://repo.maven.apache.org/maven2'
foreach($item in @(@('com/alibaba/csp','sentinel-core','1.8.8'),@('com/alibaba/csp','sentinel-transport-simple-http','1.8.8'),@('com/alibaba/csp','sentinel-transport-common','1.8.8'),@('com/alibaba/csp','sentinel-datasource-extension','1.8.8'),@('com/alibaba','fastjson','1.2.83'),@('org/apache/skywalking','apm-toolkit-trace','9.2.0'))){
 $taskName="$($item[1])-$($item[2]).jar";Get-TaskFile "$taskMaven/$($item[0])/$($item[1])/$($item[2])/$taskName" (Join-Path $taskRoot "lib/$taskName")
}
Get-TaskFile 'https://github.com/alibaba/Sentinel/releases/download/1.8.8/sentinel-dashboard-1.8.8.jar' (Join-Path $taskHome 'sentinel-dashboard.jar')
foreach($item in @(@{path='9.7.0/apache-skywalking-apm-9.7.0.tar.gz';folder='apache-skywalking-apm-bin';archive='oap.tar.gz'},@{path='java-agent/9.2.0/apache-skywalking-java-agent-9.2.0.tgz';folder='skywalking-agent';archive='agent.tgz'})){
 if(Test-Path -LiteralPath (Join-Path $taskHome $item.folder)){continue}
 $taskArchive=Join-Path $taskHome $item.archive
 Get-TaskFile "https://mirrors.huaweicloud.com/apache/skywalking/$($item.path)" $taskArchive
 $taskExpected=(Invoke-WebRequest "https://archive.apache.org/dist/skywalking/$($item.path).sha512" -TimeoutSec 30).Content
 if($taskExpected -is [byte[]]){$taskExpected=[Text.Encoding]::UTF8.GetString($taskExpected)}
 if($taskExpected -notmatch (Get-FileHash -LiteralPath $taskArchive -Algorithm SHA512).Hash){throw "Official SHA512 mismatch: $taskArchive"}
 & tar.exe -xzf $taskArchive -C $taskHome
 if($LASTEXITCODE -ne 0){throw 'Archive extraction failed'}
}
Write-Host "Sentinel and SkyWalking installed in $taskHome"
