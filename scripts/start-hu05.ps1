$ErrorActionPreference = 'Stop'

& (Join-Path $PSScriptRoot 'start-hu04.ps1')
if ($LASTEXITCODE -ne 0) { throw 'No se pudo preparar HU-05.' }
Write-Host 'HU-05 lista. Consulta docs/hu-05-local.md para probar la asignación.'
