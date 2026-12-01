$ErrorActionPreference = 'Stop'
& (Join-Path $PSScriptRoot 'start-hu06.ps1')
if ($LASTEXITCODE -ne 0) { throw 'No se pudo preparar HU-07.' }
Write-Host 'HU-07 lista. Consulta docs/hu-07-local.md para probar comentarios.'
