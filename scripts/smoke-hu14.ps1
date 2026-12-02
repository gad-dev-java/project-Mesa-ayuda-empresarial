$ErrorActionPreference = 'Stop'
if (-not $env:HELPDESK_ADMIN_PASSWORD -or -not $env:HELPDESK_DEMO_PASSWORD) {
    throw 'Define HELPDESK_ADMIN_PASSWORD y HELPDESK_DEMO_PASSWORD.'
}
$keycloak = 'http://localhost:8081'
$gateway = 'http://localhost:8080'
$day = (Get-Date).ToUniversalTime().ToString('yyyy-MM-dd')
$metricsUrl = "$gateway/api/v1/metrics/overview?from=$day&to=$day"

function Get-Token([string]$realm, [string]$client, [string]$user, [string]$password) {
    (Invoke-RestMethod -Method Post -Uri "$keycloak/realms/$realm/protocol/openid-connect/token" `
        -ContentType 'application/x-www-form-urlencoded' `
        -Body @{ client_id = $client; grant_type = 'password'; username = $user;
                 password = $password }).access_token
}
function Get-Metrics([string]$token) {
    Invoke-RestMethod -Uri $metricsUrl -Headers @{ Authorization = "Bearer $token" }
}
function Change-Priority([string]$id, [string]$token, [string]$priority,
        [string]$reason, [int]$version, [string]$key) {
    Invoke-RestMethod -Method Patch -Uri "$gateway/api/v1/tickets/$id/priority" `
        -Headers @{ Authorization = "Bearer $token"; 'Idempotency-Key' = $key } `
        -ContentType 'application/json' `
        -Body (@{ priority = $priority; reason = $reason; expectedVersion = $version } | ConvertTo-Json)
}
function Assert-Status([scriptblock]$request, [int]$expected) {
    try {
        & $request | Out-Null
        $actual = 200
    } catch {
        if (-not $_.Exception.Response) { throw }
        $actual = [int]$_.Exception.Response.StatusCode
    }
    if ($actual -ne $expected) { throw "Respuesta HTTP $actual; se esperaba $expected." }
}

$master = Get-Token 'master' 'admin-cli' 'local-admin' $env:HELPDESK_ADMIN_PASSWORD
$management = @{ Authorization = "Bearer $master" }
$client = (Invoke-RestMethod -Uri "$keycloak/admin/realms/helpdesk/clients?clientId=helpdesk-spa" `
    -Headers $management)[0]
if (-not $client) { throw 'Cliente helpdesk-spa no encontrado.' }
$originalGrant = $client.directAccessGrantsEnabled
try {
    $client.directAccessGrantsEnabled = $true
    Invoke-RestMethod -Method Put -Uri "$keycloak/admin/realms/helpdesk/clients/$($client.id)" `
        -Headers $management -ContentType 'application/json' `
        -Body ($client | ConvertTo-Json -Depth 30) | Out-Null
    $admin = Get-Token 'helpdesk' 'helpdesk-spa' 'admin-demo' $env:HELPDESK_DEMO_PASSWORD
    $employee = Get-Token 'helpdesk' 'helpdesk-spa' 'empleado' $env:HELPDESK_DEMO_PASSWORD
    $suffix = [guid]::NewGuid().ToString('N').Substring(0, 8)
    $category = Invoke-RestMethod -Method Post -Uri "$gateway/api/v1/categories" `
        -Headers @{ Authorization = "Bearer $admin" } -ContentType 'application/json' `
        -Body (@{ name = "HU14-$suffix" } | ConvertTo-Json)
    $ticket = Invoke-RestMethod -Method Post -Uri "$gateway/api/v1/tickets" `
        -Headers @{ Authorization = "Bearer $employee"; 'Idempotency-Key' = [guid]::NewGuid().ToString() } `
        -ContentType 'application/json' `
        -Body (@{ title = "Prioridad HU14 $suffix"; description = 'Prueba local de prioridad y SLA';
                categoryId = $category.id; priority = 'MEDIUM' } | ConvertTo-Json)
    $before = Get-Metrics $admin
    $key = [guid]::NewGuid().ToString()
    $updated = Change-Priority $ticket.id $admin 'HIGH' 'Impacto elevado' $ticket.version $key
    if ($updated.priority -ne 'HIGH' -or $updated.version -ne $ticket.version + 1 -or
            $updated.responseDueAt -ne $ticket.responseDueAt -or
            $updated.resolutionDueAt -ne $ticket.resolutionDueAt) {
        throw 'La prioridad, versión o los plazos SLA son incorrectos.'
    }
    $changes = @($updated.history | Where-Object action -eq 'PRIORITY_CHANGED')
    if ($changes.Count -ne 1 -or $changes[0].oldValue -ne 'MEDIUM' -or
            $changes[0].newValue -ne 'HIGH' -or $changes[0].reason -ne 'Impacto elevado') {
        throw 'Falta el historial del cambio de prioridad.'
    }
    $after = Get-Metrics $admin
    if ($after.byPriority.HIGH -ne $before.byPriority.HIGH + 1 -or
            $after.byPriority.MEDIUM -ne $before.byPriority.MEDIUM - 1) {
        throw 'Las métricas cacheadas no reflejan la nueva prioridad.'
    }
    $replayed = Change-Priority $ticket.id $admin 'HIGH' 'Impacto elevado' $ticket.version $key
    $same = Change-Priority $ticket.id $admin 'HIGH' 'Sin cambio' $updated.version `
        ([guid]::NewGuid().ToString())
    if ($replayed.version -ne $updated.version -or $same.version -ne $updated.version -or
            @($same.history | Where-Object action -eq 'PRIORITY_CHANGED').Count -ne 1) {
        throw 'Un reintento o prioridad igual generó otro cambio.'
    }
    Assert-Status { Change-Priority $ticket.id $employee 'LOW' 'No autorizado' $updated.version `
            ([guid]::NewGuid().ToString()) } 403
    Assert-Status { Change-Priority $ticket.id $admin 'LOW' '  ' $updated.version `
            ([guid]::NewGuid().ToString()) } 400
    Assert-Status { Change-Priority $ticket.id $admin 'LOW' 'Versión anterior' $ticket.version `
            ([guid]::NewGuid().ToString()) } 409
    Write-Host "HU-14 smoke OK. Ticket: $($ticket.id)"
} finally {
    $client.directAccessGrantsEnabled = $originalGrant
    Invoke-RestMethod -Method Put -Uri "$keycloak/admin/realms/helpdesk/clients/$($client.id)" `
        -Headers $management -ContentType 'application/json' `
        -Body ($client | ConvertTo-Json -Depth 30) | Out-Null
}
