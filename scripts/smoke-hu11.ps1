$ErrorActionPreference = 'Stop'
if (-not $env:HELPDESK_ADMIN_PASSWORD -or -not $env:HELPDESK_DEMO_PASSWORD) {
    throw 'Define HELPDESK_ADMIN_PASSWORD y HELPDESK_DEMO_PASSWORD.'
}
$keycloak = 'http://localhost:8081'
$gateway = 'http://localhost:8080'
$profile = 'helpdesk-hu01'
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
function Get-Detail([string]$token, [string]$ticketId) {
    Invoke-RestMethod -Uri "$gateway/api/v1/tickets/$ticketId" `
        -Headers @{ Authorization = "Bearer $token" }
}
function Get-BreachNotifications([string]$token, [string]$ticketId) {
    $page = Invoke-RestMethod -Uri "$gateway/api/v1/notifications?size=100" `
        -Headers @{ Authorization = "Bearer $token" }
    @( $page.items | Where-Object { $_.ticketId -eq $ticketId -and $_.type -eq 'TicketSlaBreached' } )
}

$management = @{ Authorization = "Bearer $(Get-MasterToken)" }
$client = (Invoke-RestMethod -Uri "$keycloak/admin/realms/helpdesk/clients?clientId=helpdesk-spa" `
    -Headers $management)[0]
if (-not $client) { throw 'Cliente helpdesk-spa no encontrado.' }
$originalGrant = $client.directAccessGrantsEnabled
$originalPolicy = $null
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
    $technicians = Invoke-RestMethod -Uri "$gateway/api/v1/technicians" `
        -Headers @{ Authorization = "Bearer $admin" }
    $technicianId = ($technicians | Where-Object displayName -eq 'Demo Tecnico' |
        Select-Object -First 1).id
    if (-not $technicianId) { throw 'Técnico de prueba no encontrado.' }
    $suffix = [guid]::NewGuid().ToString('N').Substring(0, 8)
    $category = Invoke-RestMethod -Method Post -Uri "$gateway/api/v1/categories" `
        -Headers @{ Authorization = "Bearer $admin" } -ContentType 'application/json' `
        -Body (@{ name = "HU11-$suffix" } | ConvertTo-Json)
    Invoke-RestMethod -Method Put -Uri $policyUrl `
        -Headers @{ Authorization = "Bearer $admin" } -ContentType 'application/json' `
        -Body (@{ responseMinutes = 1; resolutionMinutes = 2 } | ConvertTo-Json) | Out-Null
    $ticket = Invoke-RestMethod -Method Post -Uri "$gateway/api/v1/tickets" `
        -Headers @{ Authorization = "Bearer $employee"; 'Idempotency-Key' = [guid]::NewGuid().ToString() } `
        -ContentType 'application/json' `
        -Body (@{ title = "SLA HU11 $suffix"; description = 'Prueba local de ambos vencimientos SLA';
                categoryId = $category.id; priority = 'HIGH' } | ConvertTo-Json)
    $assigned = Invoke-RestMethod -Method Post -Uri "$gateway/api/v1/tickets/$($ticket.id)/assign" `
        -Headers @{ Authorization = "Bearer $admin"; 'Idempotency-Key' = [guid]::NewGuid().ToString() } `
        -ContentType 'application/json' `
        -Body (@{ assigneeId = $technicianId; expectedVersion = 0 } | ConvertTo-Json)
    if ($assigned.assigneeId -ne $technicianId) { throw 'No se asignó el ticket.' }

    $detail = $null
    for ($attempt = 0; $attempt -lt 42; $attempt++) {
        $detail = Get-Detail $admin $ticket.id
        if ($detail.responseBreached -and $detail.resolutionBreached) { break }
        Start-Sleep -Seconds 5
    }
    if (-not $detail.responseBreached -or -not $detail.resolutionBreached) {
        throw 'El detector no marcó ambos vencimientos en 210 segundos.'
    }
    $breaches = @( $detail.history | Where-Object action -eq 'SLA_BREACHED' )
    if ($breaches.Count -ne 2 -or
            @($breaches | Where-Object newValue -eq 'FIRST_RESPONSE').Count -ne 1 -or
            @($breaches | Where-Object newValue -eq 'RESOLUTION').Count -ne 1) {
        throw 'El historial no tiene exactamente un registro por tipo.'
    }
    $overdue = Invoke-RestMethod -Uri "$gateway/api/v1/tickets?breached=true" `
        -Headers @{ Authorization = "Bearer $admin" }
    if (@($overdue.items | Where-Object id -eq $ticket.id).Count -ne 1) {
        throw 'El panel ADMIN no incluye el ticket vencido.'
    }
    $technicianOverdue = Invoke-RestMethod -Uri "$gateway/api/v1/tickets?breached=true" `
        -Headers @{ Authorization = "Bearer $technician" }
    if (@($technicianOverdue.items | Where-Object id -eq $ticket.id).Count -ne 1) {
        throw 'El panel técnico no incluye el ticket vencido.'
    }
    for ($attempt = 0; $attempt -lt 20; $attempt++) {
        $notifications = @(Get-BreachNotifications $technician $ticket.id)
        if ($notifications.Count -eq 2) { break }
        Start-Sleep -Seconds 3
    }
    if ($notifications.Count -ne 2) { throw 'El técnico no recibió dos alertas SLA.' }
    if (@(Get-BreachNotifications $employee $ticket.id).Count -ne 0) {
        throw 'El solicitante recibió una alerta SLA que no le corresponde.'
    }
    Start-Sleep -Seconds 35
    if (@(Get-BreachNotifications $technician $ticket.id).Count -ne 2) {
        throw 'Una ejecución repetida duplicó alertas.'
    }
    Write-Host 'HU-11 smoke OK: dos incumplimientos, historial, panel, destinatario e idempotencia.'
} finally {
    try {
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
