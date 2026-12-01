$ErrorActionPreference = 'Stop'

& (Join-Path $PSScriptRoot 'start-hu02.ps1')
if ($LASTEXITCODE -ne 0) { throw 'No se pudo preparar HU-03.' }
Write-Host 'HU-03 lista. Consulta docs/hu-03-local.md para crear un ticket.'
