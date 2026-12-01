$ErrorActionPreference = 'Stop'

& (Join-Path $PSScriptRoot 'start-hu05.ps1')
if ($LASTEXITCODE -ne 0) { throw 'No se pudo preparar HU-06.' }
Write-Host 'HU-06 lista. Consulta docs/hu-06-local.md para probar las transiciones.'
