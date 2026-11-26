param(
  [int]$ApiPort = 18108,
  [switch]$WithFrontendBuild
)

$ErrorActionPreference = "Stop"
. (Join-Path $PSScriptRoot "initialize_utf8.ps1")
$repoRoot = Split-Path -Parent $PSScriptRoot
Set-Location $repoRoot

function Find-Executable {
  param(
    [string]$Name,
    [string[]]$Candidates
  )

  foreach ($candidate in $Candidates) {
    if (-not [string]::IsNullOrWhiteSpace($candidate) -and (Test-Path -LiteralPath $candidate)) {
      return (Resolve-Path -LiteralPath $candidate).Path
    }
  }

  $command = Get-Command $Name -ErrorAction SilentlyContinue | Select-Object -First 1
  if ($command) {
    return $command.Source
  }
  return $null
}

function Test-PortFree {
  param([int]$Port)
  $listener = $null
  try {
    $listener = [System.Net.Sockets.TcpListener]::new([System.Net.IPAddress]::Loopback, $Port)
    $listener.Start()
    return $true
  } catch {
    return $false
  } finally {
    if ($listener) {
      $listener.Stop()
    }
  }
}

function Find-FreePort {
  param([int]$PreferredPort)
  for ($port = $PreferredPort; $port -le ($PreferredPort + 80); $port++) {
    if (Test-PortFree -Port $port) {
      return $port
    }
  }
  throw "No free API test port found."
}

$portableJdkBin = Join-Path $repoRoot "runtime\jdk\bin"
$javaExe = Find-Executable "java.exe" @(
  (Join-Path $portableJdkBin "java.exe"),
  (Join-Path $repoRoot "jdk\bin\java.exe")
)
$javacExe = Find-Executable "javac.exe" @(
  (Join-Path $portableJdkBin "javac.exe"),
  (Join-Path $repoRoot "jdk\bin\javac.exe")
)
$nodeExe = Find-Executable "node.exe" @(
  (Join-Path $repoRoot "runtime\node\node.exe"),
  (Join-Path $repoRoot "node\node.exe")
)

if (-not $javaExe) { throw "java.exe not found." }
if (-not $javacExe) { throw "javac.exe not found." }

if ($WithFrontendBuild) {
  if (-not $nodeExe) { throw "node.exe not found." }
  Push-Location (Join-Path $repoRoot "frontend")
  try {
    Write-Host "[BASELINE] Frontend build: npm script equivalent"
    & $nodeExe "node_modules\typescript\bin\tsc" -b
    if ($LASTEXITCODE -ne 0) { throw "TypeScript build failed." }
    & $nodeExe "node_modules\vite\bin\vite.js" build
    if ($LASTEXITCODE -ne 0) { throw "Vite build failed." }
  } finally {
    Pop-Location
  }
}

$port = Find-FreePort -PreferredPort $ApiPort
$logDir = Join-Path $repoRoot "artifacts\test-logs"
New-Item -ItemType Directory -Force -Path $logDir | Out-Null
$apiOut = Join-Path $logDir "baseline-api.out.log"
$apiErr = Join-Path $logDir "baseline-api.err.log"
Remove-Item -LiteralPath $apiOut, $apiErr -Force -ErrorAction SilentlyContinue

$outDir = Join-Path $repoRoot "build-classes"
New-Item -ItemType Directory -Force -Path $outDir | Out-Null
$classpath = @(
  (Join-Path $repoRoot "build-classes"),
  (Join-Path $repoRoot "generated-src"),
  (Join-Path $repoRoot "lib\*"),
  (Join-Path $repoRoot "lib\antlr-4.13.2-complete.jar")
) -join ";"

Write-Host "[BASELINE] Compile backend API"
& $javacExe "-J-Dfile.encoding=UTF-8" "-J-Dstdout.encoding=UTF-8" "-J-Dstderr.encoding=UTF-8" -encoding UTF-8 -sourcepath (Join-Path $repoRoot "source") -cp $classpath -d $outDir (Join-Path $repoRoot "source\server\FrontendApiServer.java")
if ($LASTEXITCODE -ne 0) { throw "Backend API compile failed." }

Write-Host "[BASELINE] Compile architecture module smoke test"
& $javacExe "-J-Dfile.encoding=UTF-8" "-J-Dstdout.encoding=UTF-8" "-J-Dstderr.encoding=UTF-8" -encoding UTF-8 -sourcepath (Join-Path $repoRoot "source") -cp $classpath -d $outDir (Join-Path $repoRoot "source\integration\ArchitectureModuleSmokeTest.java")
if ($LASTEXITCODE -ne 0) { throw "Architecture module smoke test compile failed." }

Write-Host "[BASELINE] Run architecture module smoke test"
& $javaExe "-Dstdout.encoding=UTF-8" "-Dstderr.encoding=UTF-8" "-Dfile.encoding=UTF-8" -cp $classpath integration.ArchitectureModuleSmokeTest
if ($LASTEXITCODE -ne 0) { throw "Architecture module smoke test failed." }

Write-Host "[BASELINE] Compile DDS message bus test"
& $javacExe "-J-Dfile.encoding=UTF-8" "-J-Dstdout.encoding=UTF-8" "-J-Dstderr.encoding=UTF-8" -encoding UTF-8 -sourcepath (Join-Path $repoRoot "source") -cp $classpath -d $outDir (Join-Path $repoRoot "source\integration\DDSMessageBusTest.java")
if ($LASTEXITCODE -ne 0) { throw "DDS message bus test compile failed." }

Write-Host "[BASELINE] Run DDS message bus test"
& $javaExe "-Dstdout.encoding=UTF-8" "-Dstderr.encoding=UTF-8" "-Dfile.encoding=UTF-8" -cp $classpath integration.DDSMessageBusTest
if ($LASTEXITCODE -ne 0) { throw "DDS message bus test failed." }

Write-Host "[BASELINE] Compile local runtime collaboration test"
& $javacExe "-J-Dfile.encoding=UTF-8" "-J-Dstdout.encoding=UTF-8" "-J-Dstderr.encoding=UTF-8" -encoding UTF-8 -sourcepath (Join-Path $repoRoot "source") -cp $classpath -d $outDir (Join-Path $repoRoot "source\integration\LocalRuntimeCollaborationTest.java")
if ($LASTEXITCODE -ne 0) { throw "Local runtime collaboration test compile failed." }

Write-Host "[BASELINE] Run local runtime collaboration test"
& $javaExe "-Dstdout.encoding=UTF-8" "-Dstderr.encoding=UTF-8" "-Dfile.encoding=UTF-8" -cp $classpath integration.LocalRuntimeCollaborationTest
if ($LASTEXITCODE -ne 0) { throw "Local runtime collaboration test failed." }

Write-Host "[BASELINE] Compile contract-driven subscription test"
& $javacExe "-J-Dfile.encoding=UTF-8" "-J-Dstdout.encoding=UTF-8" "-J-Dstderr.encoding=UTF-8" -encoding UTF-8 -sourcepath (Join-Path $repoRoot "source") -cp $classpath -d $outDir (Join-Path $repoRoot "source\integration\ContractDrivenSubscriptionTest.java")
if ($LASTEXITCODE -ne 0) { throw "Contract-driven subscription test compile failed." }

Write-Host "[BASELINE] Run contract-driven subscription test"
& $javaExe "-Dstdout.encoding=UTF-8" "-Dstderr.encoding=UTF-8" "-Dfile.encoding=UTF-8" -cp $classpath integration.ContractDrivenSubscriptionTest
if ($LASTEXITCODE -ne 0) { throw "Contract-driven subscription test failed." }

Write-Host "[BASELINE] Compile runtime coordination policy test"
& $javacExe "-J-Dfile.encoding=UTF-8" "-J-Dstdout.encoding=UTF-8" "-J-Dstderr.encoding=UTF-8" -encoding UTF-8 -sourcepath (Join-Path $repoRoot "source") -cp $classpath -d $outDir (Join-Path $repoRoot "source\integration\RuntimeCoordinationPolicyTest.java")
if ($LASTEXITCODE -ne 0) { throw "Runtime coordination policy test compile failed." }

Write-Host "[BASELINE] Run runtime coordination policy test"
& $javaExe "-Dstdout.encoding=UTF-8" "-Dstderr.encoding=UTF-8" "-Dfile.encoding=UTF-8" -cp $classpath integration.RuntimeCoordinationPolicyTest
if ($LASTEXITCODE -ne 0) { throw "Runtime coordination policy test failed." }

Write-Host "[BASELINE] Compile full closed-loop scenario test"
& $javacExe "-J-Dfile.encoding=UTF-8" "-J-Dstdout.encoding=UTF-8" "-J-Dstderr.encoding=UTF-8" -encoding UTF-8 -sourcepath (Join-Path $repoRoot "source") -cp $classpath -d $outDir (Join-Path $repoRoot "source\integration\FullClosedLoopScenarioTest.java")
if ($LASTEXITCODE -ne 0) { throw "Full closed-loop scenario test compile failed." }

Write-Host "[BASELINE] Run full closed-loop scenario test"
& $javaExe "-Dstdout.encoding=UTF-8" "-Dstderr.encoding=UTF-8" "-Dfile.encoding=UTF-8" -cp $classpath integration.FullClosedLoopScenarioTest
if ($LASTEXITCODE -ne 0) { throw "Full closed-loop scenario test failed." }

Write-Host "[BASELINE] Compile heterogeneous protocol adapter test"
& $javacExe "-J-Dfile.encoding=UTF-8" "-J-Dstdout.encoding=UTF-8" "-J-Dstderr.encoding=UTF-8" -encoding UTF-8 -sourcepath (Join-Path $repoRoot "source") -cp $classpath -d $outDir (Join-Path $repoRoot "source\integration\HeterogeneousProtocolAdapterTest.java")
if ($LASTEXITCODE -ne 0) { throw "Heterogeneous protocol adapter test compile failed." }

Write-Host "[BASELINE] Run heterogeneous protocol adapter test"
& $javaExe "-Dstdout.encoding=UTF-8" "-Dstderr.encoding=UTF-8" "-Dfile.encoding=UTF-8" -cp $classpath integration.HeterogeneousProtocolAdapterTest
if ($LASTEXITCODE -ne 0) { throw "Heterogeneous protocol adapter test failed." }

foreach ($testName in @('StructuredMissionContractTest','GoldenIdlEvidenceTest','CommunicationCausalityTest','CampusKnowledgeTest','CampusCausalityTest','TaskMessageValidationTest','TaskContractConsistencyTest','InteractiveTaskContractTest','InteractiveSimulationEvidenceTest')) {
  & $javacExe "-J-Dfile.encoding=UTF-8" "-J-Dstdout.encoding=UTF-8" "-J-Dstderr.encoding=UTF-8" -encoding UTF-8 -sourcepath (Join-Path $repoRoot "source") -cp $classpath -d $outDir (Join-Path $repoRoot "source\integration\$testName.java")
  if ($LASTEXITCODE -ne 0) { throw "$testName compile failed" }
  & $javaExe "-Dstdout.encoding=UTF-8" "-Dstderr.encoding=UTF-8" -cp $classpath "integration.$testName"
  if ($LASTEXITCODE -ne 0) { throw "$testName failed" }
}

Write-Host "[BASELINE] Compile golden instance round-trip test"
& $javacExe "-J-Dfile.encoding=UTF-8" "-J-Dstdout.encoding=UTF-8" "-J-Dstderr.encoding=UTF-8" -encoding UTF-8 -sourcepath (Join-Path $repoRoot "source") -cp $classpath -d $outDir (Join-Path $repoRoot "source\integration\GoldenInstanceRoundTripTest.java")
if ($LASTEXITCODE -ne 0) { throw "Golden instance round-trip test compile failed." }

Write-Host "[BASELINE] Run golden instance round-trip test"
& $javaExe "-Dstdout.encoding=UTF-8" "-Dstderr.encoding=UTF-8" "-Dfile.encoding=UTF-8" -cp $classpath integration.GoldenInstanceRoundTripTest
if ($LASTEXITCODE -ne 0) { throw "Golden instance round-trip test failed." }

Write-Host "[BASELINE] Compile BML 5W contract test"
& $javacExe "-J-Dfile.encoding=UTF-8" "-J-Dstdout.encoding=UTF-8" "-J-Dstderr.encoding=UTF-8" -encoding UTF-8 -sourcepath (Join-Path $repoRoot "source") -cp $classpath -d $outDir (Join-Path $repoRoot "source\integration\BmlFiveWContractTest.java")
if ($LASTEXITCODE -ne 0) { throw "BML 5W contract test compile failed." }

Write-Host "[BASELINE] Run BML 5W contract test"
& $javaExe "-Dstdout.encoding=UTF-8" "-Dstderr.encoding=UTF-8" "-Dfile.encoding=UTF-8" -cp $classpath integration.BmlFiveWContractTest
if ($LASTEXITCODE -ne 0) { throw "BML 5W contract test failed." }

Write-Host "[BASELINE] Compile AEP84/STANAG4586 protocol adapter test"
& $javacExe "-J-Dfile.encoding=UTF-8" "-J-Dstdout.encoding=UTF-8" "-J-Dstderr.encoding=UTF-8" -encoding UTF-8 -sourcepath (Join-Path $repoRoot "source") -cp $classpath -d $outDir (Join-Path $repoRoot "source\integration\Aep84ProtocolAdapterTest.java")
if ($LASTEXITCODE -ne 0) { throw "AEP84 protocol adapter test compile failed." }

Write-Host "[BASELINE] Run AEP84/STANAG4586 protocol adapter test"
& $javaExe "-Dstdout.encoding=UTF-8" "-Dstderr.encoding=UTF-8" "-Dfile.encoding=UTF-8" -cp $classpath integration.Aep84ProtocolAdapterTest
if ($LASTEXITCODE -ne 0) { throw "AEP84 protocol adapter test failed." }

Write-Host "[BASELINE] Compile ROS2 DDS adapter test"
& $javacExe "-J-Dfile.encoding=UTF-8" "-J-Dstdout.encoding=UTF-8" "-J-Dstderr.encoding=UTF-8" -encoding UTF-8 -sourcepath (Join-Path $repoRoot "source") -cp $classpath -d $outDir (Join-Path $repoRoot "source\integration\Ros2DdsAdapterTest.java")
if ($LASTEXITCODE -ne 0) { throw "ROS2 DDS adapter test compile failed." }

Write-Host "[BASELINE] Run ROS2 DDS adapter test"
& $javaExe "-Dstdout.encoding=UTF-8" "-Dstderr.encoding=UTF-8" "-Dfile.encoding=UTF-8" -cp $classpath integration.Ros2DdsAdapterTest
if ($LASTEXITCODE -ne 0) { throw "ROS2 DDS adapter test failed." }

Write-Host "[BASELINE] Compile ROS2 live bridge test"
& $javacExe "-J-Dfile.encoding=UTF-8" "-J-Dstdout.encoding=UTF-8" "-J-Dstderr.encoding=UTF-8" -encoding UTF-8 -sourcepath (Join-Path $repoRoot "source") -cp $classpath -d $outDir (Join-Path $repoRoot "source\integration\Ros2LiveBridgeTest.java")
if ($LASTEXITCODE -ne 0) { throw "ROS2 live bridge test compile failed." }

Write-Host "[BASELINE] Run ROS2 live bridge test"
& $javaExe "-Dstdout.encoding=UTF-8" "-Dstderr.encoding=UTF-8" "-Dfile.encoding=UTF-8" -cp $classpath integration.Ros2LiveBridgeTest
if ($LASTEXITCODE -ne 0) { throw "ROS2 live bridge test failed." }

Write-Host "[BASELINE] Compile ROS2 inbound bridge test"
& $javacExe "-J-Dfile.encoding=UTF-8" "-J-Dstdout.encoding=UTF-8" "-J-Dstderr.encoding=UTF-8" -encoding UTF-8 -sourcepath (Join-Path $repoRoot "source") -cp $classpath -d $outDir (Join-Path $repoRoot "source\integration\Ros2InboundBridgeTest.java")
if ($LASTEXITCODE -ne 0) { throw "ROS2 inbound bridge test compile failed." }

Write-Host "[BASELINE] Run ROS2 inbound bridge test"
& $javaExe "-Dstdout.encoding=UTF-8" "-Dstderr.encoding=UTF-8" "-Dfile.encoding=UTF-8" -cp $classpath integration.Ros2InboundBridgeTest
if ($LASTEXITCODE -ne 0) { throw "ROS2 inbound bridge test failed." }

Write-Host "[BASELINE] Compile ROS2 bidirectional closed-loop test"
& $javacExe "-J-Dfile.encoding=UTF-8" "-J-Dstdout.encoding=UTF-8" "-J-Dstderr.encoding=UTF-8" -encoding UTF-8 -sourcepath (Join-Path $repoRoot "source") -cp $classpath -d $outDir (Join-Path $repoRoot "source\integration\Ros2BidirectionalClosedLoopTest.java")
if ($LASTEXITCODE -ne 0) { throw "ROS2 bidirectional closed-loop test compile failed." }

Write-Host "[BASELINE] Run ROS2 bidirectional closed-loop test"
& $javaExe "-Dstdout.encoding=UTF-8" "-Dstderr.encoding=UTF-8" "-Dfile.encoding=UTF-8" -cp $classpath integration.Ros2BidirectionalClosedLoopTest
if ($LASTEXITCODE -ne 0) { throw "ROS2 bidirectional closed-loop test failed." }

Write-Host "[BASELINE] Compile virtual traffic simulation test"
& $javacExe "-J-Dfile.encoding=UTF-8" "-J-Dstdout.encoding=UTF-8" "-J-Dstderr.encoding=UTF-8" -encoding UTF-8 -sourcepath (Join-Path $repoRoot "source") -cp $classpath -d $outDir (Join-Path $repoRoot "source\integration\VirtualTrafficSimulationServiceTest.java")
if ($LASTEXITCODE -ne 0) { throw "Virtual traffic simulation test compile failed." }

Write-Host "[BASELINE] Run virtual traffic simulation test"
& $javaExe "-Dstdout.encoding=UTF-8" "-Dstderr.encoding=UTF-8" "-Dfile.encoding=UTF-8" -cp $classpath integration.VirtualTrafficSimulationServiceTest
if ($LASTEXITCODE -ne 0) { throw "Virtual traffic simulation test failed." }

Write-Host "[BASELINE] Compile Agent runtime policy test"
& $javacExe "-J-Dfile.encoding=UTF-8" "-J-Dstdout.encoding=UTF-8" "-J-Dstderr.encoding=UTF-8" -encoding UTF-8 -sourcepath (Join-Path $repoRoot "source") -cp $classpath -d $outDir (Join-Path $repoRoot "source\integration\AgentRuntimePolicyTest.java")
if ($LASTEXITCODE -ne 0) { throw "Agent runtime policy test compile failed." }

Write-Host "[BASELINE] Run Agent runtime policy test"
& $javaExe "-Dstdout.encoding=UTF-8" "-Dstderr.encoding=UTF-8" "-Dfile.encoding=UTF-8" -cp $classpath integration.AgentRuntimePolicyTest
if ($LASTEXITCODE -ne 0) { throw "Agent runtime policy test failed." }

Write-Host "[BASELINE] Compile Agent policy model test"
& $javacExe "-J-Dfile.encoding=UTF-8" "-J-Dstdout.encoding=UTF-8" "-J-Dstderr.encoding=UTF-8" -encoding UTF-8 -sourcepath (Join-Path $repoRoot "source") -cp $classpath -d $outDir (Join-Path $repoRoot "source\integration\AgentPolicyModelTest.java")
if ($LASTEXITCODE -ne 0) { throw "Agent policy model test compile failed." }

Write-Host "[BASELINE] Run Agent policy model test"
& $javaExe "-Dstdout.encoding=UTF-8" "-Dstderr.encoding=UTF-8" "-Dfile.encoding=UTF-8" -cp $classpath integration.AgentPolicyModelTest
if ($LASTEXITCODE -ne 0) { throw "Agent policy model test failed." }

Write-Host "[BASELINE] Compile Agent policy variants test"
& $javacExe "-J-Dfile.encoding=UTF-8" "-J-Dstdout.encoding=UTF-8" "-J-Dstderr.encoding=UTF-8" -encoding UTF-8 -sourcepath (Join-Path $repoRoot "source") -cp $classpath -d $outDir (Join-Path $repoRoot "source\integration\AgentPolicyVariantsTest.java")
if ($LASTEXITCODE -ne 0) { throw "Agent policy variants test compile failed." }

Write-Host "[BASELINE] Run Agent policy variants test"
& $javaExe "-Dstdout.encoding=UTF-8" "-Dstderr.encoding=UTF-8" "-Dfile.encoding=UTF-8" -cp $classpath integration.AgentPolicyVariantsTest
if ($LASTEXITCODE -ne 0) { throw "Agent policy variants test failed." }

Write-Host "[BASELINE] Compile PolicyEvaluator test"
& $javacExe "-J-Dfile.encoding=UTF-8" "-J-Dstdout.encoding=UTF-8" "-J-Dstderr.encoding=UTF-8" -encoding UTF-8 -sourcepath (Join-Path $repoRoot "source") -cp $classpath -d $outDir (Join-Path $repoRoot "source\integration\PolicyEvaluatorTest.java")
if ($LASTEXITCODE -ne 0) { throw "PolicyEvaluator test compile failed." }

Write-Host "[BASELINE] Run PolicyEvaluator test"
& $javaExe "-Dstdout.encoding=UTF-8" "-Dstderr.encoding=UTF-8" "-Dfile.encoding=UTF-8" -cp $classpath integration.PolicyEvaluatorTest
if ($LASTEXITCODE -ne 0) { throw "PolicyEvaluator test failed." }

Write-Host "[BASELINE] Compile PolicyOptimizationService test"
& $javacExe "-J-Dfile.encoding=UTF-8" "-J-Dstdout.encoding=UTF-8" "-J-Dstderr.encoding=UTF-8" -encoding UTF-8 -sourcepath (Join-Path $repoRoot "source") -cp $classpath -d $outDir (Join-Path $repoRoot "source\integration\PolicyOptimizationServiceTest.java")
if ($LASTEXITCODE -ne 0) { throw "PolicyOptimizationService test compile failed." }

Write-Host "[BASELINE] Run PolicyOptimizationService test"
& $javaExe "-Dstdout.encoding=UTF-8" "-Dstderr.encoding=UTF-8" "-Dfile.encoding=UTF-8" -cp $classpath integration.PolicyOptimizationServiceTest
if ($LASTEXITCODE -ne 0) { throw "PolicyOptimizationService test failed." }

Write-Host "[BASELINE] Compile RL interface reservation test"
& $javacExe "-J-Dfile.encoding=UTF-8" "-J-Dstdout.encoding=UTF-8" "-J-Dstderr.encoding=UTF-8" -encoding UTF-8 -sourcepath (Join-Path $repoRoot "source") -cp $classpath -d $outDir (Join-Path $repoRoot "source\integration\RLInterfaceReservationTest.java")
if ($LASTEXITCODE -ne 0) { throw "RL interface reservation test compile failed." }

Write-Host "[BASELINE] Run RL interface reservation test"
& $javaExe "-Dstdout.encoding=UTF-8" "-Dstderr.encoding=UTF-8" "-Dfile.encoding=UTF-8" -cp $classpath integration.RLInterfaceReservationTest
if ($LASTEXITCODE -ne 0) { throw "RL interface reservation test failed." }

Write-Host "[BASELINE] Compile WorldModel test"
& $javacExe "-J-Dfile.encoding=UTF-8" "-J-Dstdout.encoding=UTF-8" "-J-Dstderr.encoding=UTF-8" -encoding UTF-8 -sourcepath (Join-Path $repoRoot "source") -cp $classpath -d $outDir (Join-Path $repoRoot "source\integration\WorldModelTest.java")
if ($LASTEXITCODE -ne 0) { throw "WorldModel test compile failed." }

Write-Host "[BASELINE] Run WorldModel test"
& $javaExe "-Dstdout.encoding=UTF-8" "-Dstderr.encoding=UTF-8" "-Dfile.encoding=UTF-8" -cp $classpath integration.WorldModelTest
if ($LASTEXITCODE -ne 0) { throw "WorldModel test failed." }

Write-Host "[BASELINE] Compile route planner test"
& $javacExe "-J-Dfile.encoding=UTF-8" "-J-Dstdout.encoding=UTF-8" "-J-Dstderr.encoding=UTF-8" -encoding UTF-8 -sourcepath (Join-Path $repoRoot "source") -cp $classpath -d $outDir (Join-Path $repoRoot "source\integration\RoutePlannerTest.java")
if ($LASTEXITCODE -ne 0) { throw "Route planner test compile failed." }

Write-Host "[BASELINE] Run route planner test"
& $javaExe "-Dstdout.encoding=UTF-8" "-Dstderr.encoding=UTF-8" "-Dfile.encoding=UTF-8" -cp $classpath integration.RoutePlannerTest
if ($LASTEXITCODE -ne 0) { throw "Route planner test failed." }

Write-Host "[BASELINE] Compile route feature selection test"
& $javacExe "-J-Dfile.encoding=UTF-8" "-J-Dstdout.encoding=UTF-8" "-J-Dstderr.encoding=UTF-8" -encoding UTF-8 -sourcepath (Join-Path $repoRoot "source") -cp $classpath -d $outDir (Join-Path $repoRoot "source\integration\RouteFeatureSelectionTest.java")
if ($LASTEXITCODE -ne 0) { throw "Route feature selection test compile failed." }

Write-Host "[BASELINE] Run route feature selection test"
& $javaExe "-Dstdout.encoding=UTF-8" "-Dstderr.encoding=UTF-8" "-Dfile.encoding=UTF-8" -cp $classpath integration.RouteFeatureSelectionTest
if ($LASTEXITCODE -ne 0) { throw "Route feature selection test failed." }

Write-Host "[BASELINE] Compile conflict resolver test"
& $javacExe "-J-Dfile.encoding=UTF-8" "-J-Dstdout.encoding=UTF-8" "-J-Dstderr.encoding=UTF-8" -encoding UTF-8 -sourcepath (Join-Path $repoRoot "source") -cp $classpath -d $outDir (Join-Path $repoRoot "source\integration\ConflictResolverTest.java")
if ($LASTEXITCODE -ne 0) { throw "Conflict resolver test compile failed." }

Write-Host "[BASELINE] Run conflict resolver test"
& $javaExe "-Dstdout.encoding=UTF-8" "-Dstderr.encoding=UTF-8" "-Dfile.encoding=UTF-8" -cp $classpath integration.ConflictResolverTest
if ($LASTEXITCODE -ne 0) { throw "Conflict resolver test failed." }

Write-Host "[BASELINE] Compile scenario library test"
& $javacExe "-J-Dfile.encoding=UTF-8" "-J-Dstdout.encoding=UTF-8" "-J-Dstderr.encoding=UTF-8" -encoding UTF-8 -sourcepath (Join-Path $repoRoot "source") -cp $classpath -d $outDir (Join-Path $repoRoot "source\integration\ScenarioLibraryTest.java")
if ($LASTEXITCODE -ne 0) { throw "Scenario library test compile failed." }

Write-Host "[BASELINE] Run scenario library test"
& $javaExe "-Dstdout.encoding=UTF-8" "-Dstderr.encoding=UTF-8" "-Dfile.encoding=UTF-8" -cp $classpath integration.ScenarioLibraryTest
if ($LASTEXITCODE -ne 0) { throw "Scenario library test failed." }

Write-Host "[BASELINE] Compile evaluation service test"
& $javacExe "-J-Dfile.encoding=UTF-8" "-J-Dstdout.encoding=UTF-8" "-J-Dstderr.encoding=UTF-8" -encoding UTF-8 -sourcepath (Join-Path $repoRoot "source") -cp $classpath -d $outDir (Join-Path $repoRoot "source\integration\EvaluationServiceTest.java")
if ($LASTEXITCODE -ne 0) { throw "Evaluation service test compile failed." }

Write-Host "[BASELINE] Run evaluation service test"
& $javaExe "-Dstdout.encoding=UTF-8" "-Dstderr.encoding=UTF-8" "-Dfile.encoding=UTF-8" -cp $classpath integration.EvaluationServiceTest
if ($LASTEXITCODE -ne 0) { throw "Evaluation service test failed." }

Write-Host "[BASELINE] Start backend API on http://127.0.0.1:$port/api"
# Start-Process joins ArgumentList items into one Windows command line.
# Quote the complete classpath explicitly so paths containing spaces or
# non-ASCII characters (for example, "Z-Link - 副本") are passed as one JVM argument.
$apiArguments = '-Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8 -cp "' + $classpath + '" server.FrontendApiServer ' + $port
$apiProcess = Start-Process -FilePath $javaExe `
  -ArgumentList $apiArguments `
  -WorkingDirectory $repoRoot `
  -RedirectStandardOutput $apiOut `
  -RedirectStandardError $apiErr `
  -WindowStyle Hidden `
  -PassThru

try {
  $ready = $false
  for ($i = 0; $i -lt 50; $i++) {
    try {
      $health = Invoke-RestMethod -Uri "http://127.0.0.1:$port/api/health" -Method Get -TimeoutSec 2
      if ($health.ok) {
        $ready = $true
        break
      }
    } catch {
      Start-Sleep -Milliseconds 400
    }
  }
  if (-not $ready) {
    if (Test-Path -LiteralPath $apiErr) { Get-Content -LiteralPath $apiErr -Tail 80 }
    if (Test-Path -LiteralPath $apiOut) { Get-Content -LiteralPath $apiOut -Tail 80 }
    throw "Backend API did not become ready."
  }

  Write-Host "[BASELINE] Run API smoke test"
  & powershell -NoProfile -ExecutionPolicy Bypass -File (Join-Path $repoRoot "tools\api_smoke_test.ps1") -BaseUrl "http://127.0.0.1:$port/api"
  if ($LASTEXITCODE -ne 0) { throw "API smoke test failed." }

  Write-Host "[BASELINE] Run intent collaboration E2E test"
  & powershell -NoProfile -ExecutionPolicy Bypass -File (Join-Path $repoRoot "tools\e2e_intent_collaboration_test.ps1") -BaseUrl "http://127.0.0.1:$port/api"
  if ($LASTEXITCODE -ne 0) { throw "Intent collaboration E2E test failed." }

& $javacExe -encoding UTF-8 -sourcepath (Join-Path $repoRoot "source") -cp $classpath -d $outDir (Join-Path $repoRoot "source\collaboration\runtime\DocumentedTelemetryInput.java") (Join-Path $repoRoot "source\collaboration\runtime\NativeMessageBatch.java") (Join-Path $repoRoot "source\integration\DocumentedSourceAdapterTest.java")
if ($LASTEXITCODE -ne 0) { throw "Documented source adapter compile failed." }
& $javaExe -cp $classpath integration.DocumentedSourceAdapterTest
if ($LASTEXITCODE -ne 0) { throw "Documented source adapter test failed." }
Write-Host "[BASELINE] Test baseline passed."
} finally {
  if ($apiProcess -and -not $apiProcess.HasExited) {
    Stop-Process -Id $apiProcess.Id -Force
  }
}
