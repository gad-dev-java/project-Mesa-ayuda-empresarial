$ErrorActionPreference = 'Stop'
& (Join-Path $PSScriptRoot 'start-hu08.ps1')
if ($LASTEXITCODE -ne 0) { throw 'No se pudo preparar HU-11.' }
kubectl --context helpdesk-hu01 rollout status deployment/helpdesk-ticket --timeout=300s
if ($LASTEXITCODE -ne 0) { throw 'El detector SLA no quedó listo.' }
Write-Host 'HU-11 lista. Consulta docs/hu-11-local.md para probar los incumplimientos.'
