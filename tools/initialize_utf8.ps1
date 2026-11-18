# Keep native process output and PowerShell's decoder on the same code page.
if ($env:OS -eq 'Windows_NT') { chcp 65001 > $null }
$utf8ConsoleEncoding = [System.Text.UTF8Encoding]::new($false)
[Console]::InputEncoding = $utf8ConsoleEncoding
[Console]::OutputEncoding = $utf8ConsoleEncoding
$OutputEncoding = $utf8ConsoleEncoding
# Windows PowerShell otherwise writes redirected text as UTF-16 and reads UTF-8
# without a BOM using the legacy ANSI code page.
$PSDefaultParameterValues['Out-File:Encoding'] = 'utf8'
$PSDefaultParameterValues['Get-Content:Encoding'] = 'utf8'
$PSDefaultParameterValues['Set-Content:Encoding'] = 'utf8'
