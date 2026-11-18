param([string]$BaseUrl='http://127.0.0.1:18120/api')
$ErrorActionPreference='Stop'
. (Join-Path $PSScriptRoot 'initialize_utf8.ps1')
$report=Invoke-RestMethod -Method Post -Uri "$BaseUrl/simulation/causality" -ContentType 'application/json' -Body '{"seed":42,"closedRoute":"A","confidence":0.95,"releaseTick":3,"ttlTicks":8}'
if(-not $report.ok -or $report.runs.Count -ne 3){throw 'Missing comparison arms'}
$normal=$report.runs | Where-Object mode -eq NORMAL
$blocked=$report.runs | Where-Object mode -eq BLOCKED
$delayed=$report.runs | Where-Object mode -eq DELAYED
if($normal.steps[1].decision.routeId -ne 'B' -or $blocked.steps[1].decision.routeId -ne 'A' -or $delayed.steps[3].decision.routeId -ne 'B'){throw 'API causality comparison failed'}
foreach($run in $report.runs){if($run.conditionsHash -ne $report.conditionsHash){throw 'Comparison conditions differ'}}
$destination=Join-Path (Split-Path -Parent $PSScriptRoot) 'artifacts/communication-causality-api-report.json'
$report | ConvertTo-Json -Depth 80 | Out-File -LiteralPath $destination -Encoding utf8
Write-Host '[PASS] Normal: Tick 1 -> B; blocked: Tick 1 -> A; delayed: Tick 3 -> B'
Write-Host "Evidence: $destination"
