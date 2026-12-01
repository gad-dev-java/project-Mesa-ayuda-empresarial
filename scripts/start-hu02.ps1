$ErrorActionPreference = 'Stop'
$repo = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$profile = 'helpdesk-hu01'

Push-Location $repo
try {
    & .\scripts\start-hu01.ps1
    if ($LASTEXITCODE -ne 0) { throw 'No se pudo preparar el entorno local.' }

    foreach ($deployment in @('helpdesk-ticket', 'helpdesk-gateway')) {
        kubectl --context $profile rollout restart "deployment/$deployment"
        if ($LASTEXITCODE -ne 0) { throw "No se pudo reiniciar $deployment." }
        kubectl --context $profile rollout status "deployment/$deployment" --timeout=300s
        if ($LASTEXITCODE -ne 0) { throw "$deployment no quedó listo." }
    }
    Write-Host 'HU-02 lista. Consulta docs/hu-02-local.md para probar las categorías.'
} finally {
    Pop-Location
}
