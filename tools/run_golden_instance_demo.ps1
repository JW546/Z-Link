param()

$ErrorActionPreference = "Stop"
. (Join-Path $PSScriptRoot "initialize_utf8.ps1")
$repoRoot = Split-Path -Parent $PSScriptRoot
Set-Location $repoRoot

# 把控制台切到 UTF-8，避免 CMD/旧终端把 Java 输出的中文显示成乱码。
chcp 65001 > $null
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8

$javaExe = Join-Path $repoRoot "runtime\jdk\bin\java.exe"
$javacExe = Join-Path $repoRoot "runtime\jdk\bin\javac.exe"
if (-not (Test-Path -LiteralPath $javaExe)) { $javaExe = "java.exe" }
if (-not (Test-Path -LiteralPath $javacExe)) { $javacExe = "javac.exe" }

$outDir = Join-Path $repoRoot "build-classes"
New-Item -ItemType Directory -Force -Path $outDir | Out-Null
$classpath = @(
  (Join-Path $repoRoot "build-classes"),
  (Join-Path $repoRoot "generated-src"),
  (Join-Path $repoRoot "lib\gson-2.10.1.jar"),
  (Join-Path $repoRoot "lib\antlr-4.13.2-complete.jar")
) -join ";"

& $javacExe -encoding UTF-8 -sourcepath (Join-Path $repoRoot "source") -cp $classpath -d $outDir `
  (Join-Path $repoRoot "source\collaboration\runtime\GoldenInstanceDemoMain.java")
if ($LASTEXITCODE -ne 0) { throw "Golden instance demo compile failed." }

& $javaExe "-Dfile.encoding=UTF-8" "-Dstdout.encoding=UTF-8" "-Dstderr.encoding=UTF-8" -cp $classpath collaboration.runtime.GoldenInstanceDemoMain
if ($LASTEXITCODE -ne 0) { throw "Golden instance demo failed." }
