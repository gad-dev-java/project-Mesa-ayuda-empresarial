$ErrorActionPreference = 'Stop'
& (Join-Path $PSScriptRoot 'start-hu11.ps1')
if ($LASTEXITCODE -ne 0) { throw 'No se pudo preparar HU-12.' }
kubectl --context helpdesk-hu01 rollout status deployment/helpdesk-redis --timeout=300s
if ($LASTEXITCODE -ne 0) { throw 'Redis no quedó listo.' }
Write-Host 'HU-12 lista. Consulta docs/hu-12-local.md para probar las métricas.'
