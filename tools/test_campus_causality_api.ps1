param([string]$BaseUrl='http://127.0.0.1:18120/api')
$ErrorActionPreference='Stop'
. (Join-Path $PSScriptRoot 'initialize_utf8.ps1')
$request=@{task='从西南大学到吾悦广场，优先安全，请无人机和路侧单元协同';delayTicks=3;ticks=12} | ConvertTo-Json
$report=Invoke-RestMethod -Method Post -Uri "$BaseUrl/simulation/campus-causality" -ContentType 'application/json; charset=utf-8' -Body ([Text.Encoding]::UTF8.GetBytes($request)) -TimeoutSec 60
if(-not $report.ok -or $report.runs.Count -ne 3){throw 'Missing campus comparison arms'}
$normal=$report.runs | Where-Object mode -eq NORMAL
$blocked=$report.runs | Where-Object mode -eq BLOCKED
$delayed=$report.runs | Where-Object mode -eq DELAYED
if($normal.frames[0].finalDecision.route -eq $blocked.frames[0].finalDecision.route){throw 'Campus message intervention had no effect'}
if($delayed.firstRouteChangeTick -ne 4){throw 'Delayed car changed before actual reception'}
foreach($run in $report.runs){if($run.conditionsHash -ne $report.conditionsHash){throw 'Conditions differ'}}
$path=Join-Path (Split-Path -Parent $PSScriptRoot) 'artifacts/campus-causality-api-report.json'
$report | ConvertTo-Json -Depth 90 | Out-File -LiteralPath $path -Encoding utf8
Write-Host '[PASS] Campus API: normal replans at tick 1, delayed at tick 4, blocked keeps original route at tick 1'
Write-Host "Evidence: $path"
