$ErrorActionPreference = 'Stop'
if (-not $env:HELPDESK_ADMIN_PASSWORD -or -not $env:HELPDESK_DEMO_PASSWORD) {
    throw 'Define HELPDESK_ADMIN_PASSWORD y HELPDESK_DEMO_PASSWORD.'
}
$profile = 'helpdesk-hu01'
$keycloak = 'http://localhost:8081'
$gateway = 'http://localhost:8080'
$day = (Get-Date).ToUniversalTime().ToString('yyyy-MM-dd')
$metricsUrl = "$gateway/api/v1/metrics/overview?from=$day&to=$day"
$policyUrl = "$gateway/api/v1/sla-policies/HIGH"

function Get-MasterToken {
    (Invoke-RestMethod -Method Post -Uri "$keycloak/realms/master/protocol/openid-connect/token" `
        -ContentType 'application/x-www-form-urlencoded' `
        -Body @{ client_id = 'admin-cli'; grant_type = 'password'; username = 'local-admin';
                 password = $env:HELPDESK_ADMIN_PASSWORD }).access_token
}
function Get-DemoToken([string]$username) {
    (Invoke-RestMethod -Method Post -Uri "$keycloak/realms/helpdesk/protocol/openid-connect/token" `
        -ContentType 'application/x-www-form-urlencoded' `
        -Body @{ client_id = 'helpdesk-spa'; grant_type = 'password'; username = $username;
                 password = $env:HELPDESK_DEMO_PASSWORD }).access_token
}
function Get-Metrics([string]$token) {
    Invoke-RestMethod -Uri $metricsUrl -Headers @{ Authorization = "Bearer $token" }
}
function Get-Detail([string]$token, [string]$ticketId) {
    Invoke-RestMethod -Uri "$gateway/api/v1/tickets/$ticketId" `
        -Headers @{ Authorization = "Bearer $token" }
}
function Transition([string]$token, [string]$ticketId, [string]$status) {
    $current = Get-Detail $token $ticketId
    Invoke-RestMethod -Method Post -Uri "$gateway/api/v1/tickets/$ticketId/transition" `
        -Headers @{ Authorization = "Bearer $token"; 'Idempotency-Key' = [guid]::NewGuid().ToString() } `
        -ContentType 'application/json' `
        -Body (@{ newStatus = $status; expectedVersion = $current.version } | ConvertTo-Json)
}

$management = @{ Authorization = "Bearer $(Get-MasterToken)" }
$client = (Invoke-RestMethod -Uri "$keycloak/admin/realms/helpdesk/clients?clientId=helpdesk-spa" `
    -Headers $management)[0]
if (-not $client) { throw 'Cliente helpdesk-spa no encontrado.' }
$originalGrant = $client.directAccessGrantsEnabled
$originalPolicy = $null
$redisStopped = $false
try {
    $client.directAccessGrantsEnabled = $true
    Invoke-RestMethod -Method Put -Uri "$keycloak/admin/realms/helpdesk/clients/$($client.id)" `
        -Headers $management -ContentType 'application/json' `
        -Body ($client | ConvertTo-Json -Depth 30) | Out-Null
    $admin = Get-DemoToken 'admin-demo'
    $employee = Get-DemoToken 'empleado'
    $technician = Get-DemoToken 'tecnico'
    $originalPolicy = Invoke-RestMethod -Uri "$gateway/api/v1/sla-policies" `
        -Headers @{ Authorization = "Bearer $admin" } |
        Where-Object priority -eq 'HIGH' | Select-Object -First 1
    if (-not $originalPolicy) { throw 'Falta la política HIGH.' }
    $technicianId = (Invoke-RestMethod -Uri "$gateway/api/v1/technicians" `
        -Headers @{ Authorization = "Bearer $admin" } |
        Where-Object displayName -eq 'Demo Tecnico' | Select-Object -First 1).id
    if (-not $technicianId) { throw 'Técnico de prueba no encontrado.' }
    $baseline = Get-Metrics $admin
    Invoke-RestMethod -Method Put -Uri $policyUrl `
        -Headers @{ Authorization = "Bearer $admin" } -ContentType 'application/json' `
        -Body (@{ responseMinutes = 1; resolutionMinutes = 2 } | ConvertTo-Json) | Out-Null
    $suffix = [guid]::NewGuid().ToString('N').Substring(0, 8)
    $category = Invoke-RestMethod -Method Post -Uri "$gateway/api/v1/categories" `
        -Headers @{ Authorization = "Bearer $admin" } -ContentType 'application/json' `
        -Body (@{ name = "HU12-$suffix" } | ConvertTo-Json)
    $ticket = Invoke-RestMethod -Method Post -Uri "$gateway/api/v1/tickets" `
        -Headers @{ Authorization = "Bearer $employee"; 'Idempotency-Key' = [guid]::NewGuid().ToString() } `
        -ContentType 'application/json' `
        -Body (@{ title = "Métricas HU12 $suffix"; description = 'Comprobación local del tablero SLA';
                categoryId = $category.id; priority = 'HIGH' } | ConvertTo-Json)
    $afterCreate = Get-Metrics $admin
    if ($afterCreate.total -ne $baseline.total + 1) { throw 'Crear el ticket no invalidó métricas.' }
    $null = Invoke-RestMethod -Method Post -Uri "$gateway/api/v1/tickets/$($ticket.id)/assign" `
        -Headers @{ Authorization = "Bearer $admin"; 'Idempotency-Key' = [guid]::NewGuid().ToString() } `
        -ContentType 'application/json' `
        -Body (@{ assigneeId = $technicianId; expectedVersion = 0 } | ConvertTo-Json)
    for ($attempt = 0; $attempt -lt 42; $attempt++) {
        $detail = Get-Detail $admin $ticket.id
        if ($detail.responseBreached -and $detail.resolutionBreached) { break }
        Start-Sleep -Seconds 5
    }
    if (-not $detail.responseBreached -or -not $detail.resolutionBreached) {
        throw 'El detector SLA no marcó ambos plazos en 210 segundos.'
    }
    $afterBreaches = Get-Metrics $admin
    if ($afterBreaches.responseBreached -ne $baseline.responseBreached + 1 -or
            $afterBreaches.resolutionBreached -ne $baseline.resolutionBreached + 1) {
        throw 'El incumplimiento SLA no invalidó métricas.'
    }
    for ($attempt = 0; $attempt -lt 20; $attempt++) {
        $inbox = Invoke-RestMethod -Uri "$gateway/api/v1/notifications?size=100" `
            -Headers @{ Authorization = "Bearer $technician" }
        $alerts = @( $inbox.items | Where-Object {
            $_.ticketId -eq $ticket.id -and $_.type -eq 'TicketSlaBreached'
        } )
        if ($alerts.Count -eq 2) { break }
        Start-Sleep -Seconds 3
    }
    if ($alerts.Count -ne 2 -or
            @($alerts | Where-Object text -eq 'Venció el plazo de primera respuesta').Count -ne 1 -or
            @($alerts | Where-Object text -eq 'Venció el plazo de resolución').Count -ne 1) {
        throw 'Falta una alerta SLA de primera respuesta o resolución.'
    }
    $null = Transition $technician $ticket.id 'IN_PROGRESS'
    $null = Transition $technician $ticket.id 'RESOLVED'
    $afterResolve = Get-Metrics $admin
    if ($afterResolve.byStatus.RESOLVED -ne $baseline.byStatus.RESOLVED + 1 -or
            $afterResolve.total -ne $afterCreate.total -or
            $null -eq $afterResolve.averageResolutionMinutes) {
        throw 'Resolver el ticket no actualizó el tablero.'
    }
    $cached = Get-Metrics $admin
    if ($cached.calculatedAt -ne $afterResolve.calculatedAt) {
        throw 'Redis no devolvió la respuesta calculada en caché.'
    }
    kubectl --context $profile scale deployment/helpdesk-redis --replicas=0 | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'No se pudo detener Redis.' }
    $redisStopped = $true
    kubectl --context $profile wait --for=delete pod -l app=helpdesk-redis --timeout=60s | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'Redis no se detuvo.' }
    $withoutRedis = Get-Metrics $admin
    if ($withoutRedis.total -ne $afterResolve.total -or
            $withoutRedis.byStatus.RESOLVED -ne $afterResolve.byStatus.RESOLVED) {
        throw 'La lectura falló sin Redis.'
    }
    Write-Host 'HU-12 smoke OK: creación, SLA, resolución, caché y lectura sin Redis.'
} finally {
    try {
        if ($redisStopped) {
            kubectl --context $profile scale deployment/helpdesk-redis --replicas=1 | Out-Null
            kubectl --context $profile rollout status deployment/helpdesk-redis --timeout=180s | Out-Null
        }
        if ($originalPolicy) {
            $admin = Get-DemoToken 'admin-demo'
            Invoke-RestMethod -Method Put -Uri $policyUrl `
                -Headers @{ Authorization = "Bearer $admin" } -ContentType 'application/json' `
                -Body (@{ responseMinutes = $originalPolicy.responseMinutes;
                         resolutionMinutes = $originalPolicy.resolutionMinutes } | ConvertTo-Json) | Out-Null
        }
    } finally {
        $client.directAccessGrantsEnabled = $originalGrant
        $management = @{ Authorization = "Bearer $(Get-MasterToken)" }
        Invoke-RestMethod -Method Put -Uri "$keycloak/admin/realms/helpdesk/clients/$($client.id)" `
            -Headers $management -ContentType 'application/json' `
            -Body ($client | ConvertTo-Json -Depth 30) | Out-Null
    }
}
