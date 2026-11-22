param()
$ErrorActionPreference='Stop'
$repoRoot=Split-Path -Parent $PSScriptRoot
Set-Location $repoRoot
. (Join-Path $PSScriptRoot 'initialize_utf8.ps1')
$destination=Join-Path $repoRoot 'artifacts\teacher-delivery'
$logs=Join-Path $destination 'logs'
New-Item -ItemType Directory -Force -Path $logs | Out-Null
$summaryPath=Join-Path $destination 'test-summary.txt'
if(Test-Path -LiteralPath $summaryPath){Remove-Item -LiteralPath $summaryPath}
$tests=@('BmlFiveWContractTest','StructuredMissionContractTest','TaskMessageValidationTest','GoldenInstanceRoundTripTest','GoldenIdlEvidenceTest','TeacherRequirementsTest')
$sources=@('source/collaboration/runtime/GoldenInstanceDemoMain.java','source/collaboration/runtime/RuntimeContractIdl.java','source/collaboration/runtime/TeacherDeliveryWriter.java','source/agent/MissionDslModel.java','source/agent/StructuredDeviceActions.java','source/collaboration/runtime/RuntimeStatusIdl.java')
$sources+=@($tests | ForEach-Object {"source/integration/$_.java"})
$classpath='build-classes;lib/*'
& './runtime/jdk/bin/javac.exe' '-J-Dfile.encoding=UTF-8' '-J-Dstdout.encoding=UTF-8' '-J-Dstderr.encoding=UTF-8' -encoding UTF-8 -sourcepath source -cp $classpath -d build-classes @sources
if($LASTEXITCODE -ne 0){throw 'Teacher delivery compile failed'}
$summary=@("Actual test run UTC: $([DateTime]::UtcNow.ToString('O'))")
foreach($test in $tests){
 & './runtime/jdk/bin/java.exe' '-Dfile.encoding=UTF-8' '-Dstdout.encoding=UTF-8' '-Dstderr.encoding=UTF-8' -cp $classpath "integration.$test" > (Join-Path $logs "$test.log") 2>&1
 if($LASTEXITCODE -ne 0){throw "$test failed; see teacher-delivery/logs"}
 $summary+="PASS $test"
 Write-Host "[PASS] $test"
}
$summary | Out-File -LiteralPath $summaryPath -Encoding utf8
Write-Host "Teacher requirements package: $destination"
