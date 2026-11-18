param([ValidateSet('api','frontend')][string]$Service='api')
$ErrorActionPreference='Stop'
$repoRoot=Split-Path -Parent $PSScriptRoot
. (Join-Path $PSScriptRoot 'initialize_utf8.ps1')
Set-Location $repoRoot
if($Service -eq 'api') {
 & './runtime/jdk/bin/javac.exe' -encoding UTF-8 -sourcepath source -cp 'build-classes;lib/*' -d build-classes source/server/FrontendApiServer.java
 if($LASTEXITCODE -ne 0){throw 'Backend compile failed'}
 & './runtime/jdk/bin/java.exe' '-Dfile.encoding=UTF-8' '-Dstdout.encoding=UTF-8' '-Dstderr.encoding=UTF-8' -cp 'build-classes;lib/*' server.FrontendApiServer 18120
} else {
 $env:VITE_API_PROXY_TARGET='http://127.0.0.1:18120'
 Set-Location (Join-Path $repoRoot 'frontend')
 & '../runtime/node/node.exe' node_modules/vite/bin/vite.js --host 127.0.0.1 --port 5174 --strictPort
}
