$ErrorActionPreference = 'Stop'
$repo = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$profile = 'helpdesk-hu01'

foreach ($name in @('HELPDESK_DB_PASSWORD', 'HELPDESK_ADMIN_PASSWORD', 'HELPDESK_DEMO_PASSWORD', 'HELPDESK_DIRECTORY_CLIENT_SECRET')) {
    if ([string]::IsNullOrWhiteSpace([Environment]::GetEnvironmentVariable($name))) {
        throw "Define $name antes de ejecutar este script."
    }
}
if (-not $env:HELPDESK_S3_ACCESS_KEY) { $env:HELPDESK_S3_ACCESS_KEY = 'helpdesk-local' }
if (-not $env:HELPDESK_S3_SECRET_KEY) { $env:HELPDESK_S3_SECRET_KEY = [guid]::NewGuid().ToString('N') }

Push-Location $repo
try {
    & .\backend\mvnw.cmd -f .\backend\pom.xml clean verify
    if ($LASTEXITCODE -ne 0) { throw 'Falló Maven.' }

    foreach ($service in @('gateway', 'ticket-service', 'notification-service')) {
        $imageName = switch ($service) {
            'ticket-service' { 'helpdesk-ticket' }
            'notification-service' { 'helpdesk-notification' }
            default { 'helpdesk-gateway' }
        }
        docker build --build-arg "SERVICE=$service" -t "${imageName}:hu01" -f .\backend\Dockerfile .
        if ($LASTEXITCODE -ne 0) { throw "No se pudo construir $service." }
        minikube -p $profile image load "${imageName}:hu01"
        if ($LASTEXITCODE -ne 0) { throw "No se pudo cargar $service en Minikube." }
    }

    kubectl --context $profile create secret generic helpdesk-local-secrets `
        --from-literal="db-password=$env:HELPDESK_DB_PASSWORD" `
        --from-literal="admin-password=$env:HELPDESK_ADMIN_PASSWORD" `
        --from-literal="demo-password=$env:HELPDESK_DEMO_PASSWORD" `
        --from-literal="directory-client-secret=$env:HELPDESK_DIRECTORY_CLIENT_SECRET" `
        --from-literal="s3-access-key=$env:HELPDESK_S3_ACCESS_KEY" `
        --from-literal="s3-secret-key=$env:HELPDESK_S3_SECRET_KEY" `
        --dry-run=client -o yaml | kubectl --context $profile apply -f -
    if ($LASTEXITCODE -ne 0) { throw 'No se pudo crear el Secret local.' }

    kubectl --context $profile apply -f .\infra\local\postgres.yaml
    if ($LASTEXITCODE -ne 0) { throw 'No se pudo iniciar PostgreSQL.' }
    kubectl --context $profile rollout status deployment/helpdesk-postgres --timeout=300s
    if ($LASTEXITCODE -ne 0) { throw 'PostgreSQL no quedó listo.' }

    kubectl --context $profile apply -k .\infra\local
    if ($LASTEXITCODE -ne 0) { throw 'Falló la aplicación de manifiestos.' }
    foreach ($deployment in @('helpdesk-postgres', 'helpdesk-keycloak', 'helpdesk-kafka', 'helpdesk-seaweedfs', 'helpdesk-redis', 'helpdesk-ticket', 'helpdesk-notification', 'helpdesk-gateway')) {
        kubectl --context $profile rollout status "deployment/$deployment" --timeout=300s
        if ($LASTEXITCODE -ne 0) { throw "No inició $deployment." }
    }
    Write-Host 'Listo. Abre terminales separadas para los port-forward indicados en docs/hu-01-local.md.'
} finally {
    Pop-Location
}
