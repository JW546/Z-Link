param()
$ErrorActionPreference = 'Stop'
$repoRoot = Split-Path -Parent $PSScriptRoot
. (Join-Path $PSScriptRoot 'initialize_utf8.ps1')
$outputDir = Join-Path $repoRoot 'artifacts\utf8-check'
New-Item -ItemType Directory -Force -Path $outputDir | Out-Null
$expected = -join ([char[]]@(0x4E2D,0x6587,0x6D4B,0x8BD5))
$sourcePath = Join-Path $outputDir 'Utf8Probe.java'
$source = 'public class Utf8Probe { public static void main(String[] args) { System.out.println("\u4e2d\u6587\u6d4b\u8bd5"); System.err.println("\u4e2d\u6587\u6d4b\u8bd5"); } }'
[IO.File]::WriteAllText($sourcePath, $source, [Text.UTF8Encoding]::new($false))
$javaBin = Join-Path $repoRoot 'runtime\jdk\bin'
& (Join-Path $javaBin 'javac.exe') -encoding UTF-8 -d $outputDir $sourcePath
if ($LASTEXITCODE -ne 0) { throw 'Probe compile failed' }
# Exercise the same native stdout/stderr -> PowerShell -> log path as the baseline.
$logPath = Join-Path $outputDir 'probe.log'
$ErrorActionPreference = 'Continue'
& (Join-Path $javaBin 'java.exe') '-Dfile.encoding=UTF-8' '-Dstdout.encoding=UTF-8' '-Dstderr.encoding=UTF-8' -cp $outputDir Utf8Probe > $logPath 2>&1
$probeExitCode = $LASTEXITCODE
$ErrorActionPreference = 'Stop' 
if ($probeExitCode -ne 0) { throw 'Probe failed' }
$decoded = Get-Content -LiteralPath $logPath -Raw -Encoding UTF8
if (($decoded.Split(@($expected), [StringSplitOptions]::None).Length - 1) -lt 2 -or $decoded.Contains([char]0xFFFD)) {
    throw 'Chinese stdout/stderr was corrupted in the PowerShell log'
}
Write-Host "[PASS] UTF-8 stdout, stderr and log: $expected"
