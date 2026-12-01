$ErrorActionPreference = 'Stop'

& (Join-Path $PSScriptRoot 'start-hu03.ps1')
if ($LASTEXITCODE -ne 0) { throw 'No se pudo preparar HU-04.' }
Write-Host 'HU-04 lista. Consulta docs/hu-04-local.md para probar las consultas.'
