$ErrorActionPreference = 'Stop'

if (-not $env:HELPDESK_ADMIN_PASSWORD -or -not $env:HELPDESK_DEMO_PASSWORD) {
    throw 'Define HELPDESK_ADMIN_PASSWORD y HELPDESK_DEMO_PASSWORD.'
}

$keycloak = 'http://localhost:8081'
$gateway = 'http://localhost:8080'
$master = Invoke-RestMethod -Method Post -Uri "$keycloak/realms/master/protocol/openid-connect/token" `
    -ContentType 'application/x-www-form-urlencoded' `
    -Body @{ client_id = 'admin-cli'; grant_type = 'password'; username = 'local-admin'; password = $env:HELPDESK_ADMIN_PASSWORD }
$management = @{ Authorization = "Bearer $($master.access_token)" }
$client = (Invoke-RestMethod -Uri "$keycloak/admin/realms/helpdesk/clients?clientId=helpdesk-spa" `
        -Headers $management)[0]
if (-not $client) { throw 'Cliente helpdesk-spa no encontrado.' }
$originalGrant = $client.directAccessGrantsEnabled

function Get-DemoToken([string]$username) {
    $token = Invoke-RestMethod -Method Post -Uri "$keycloak/realms/helpdesk/protocol/openid-connect/token" `
        -ContentType 'application/x-www-form-urlencoded' `
        -Body @{ client_id = 'helpdesk-spa'; grant_type = 'password'; username = $username; password = $env:HELPDESK_DEMO_PASSWORD }
    return $token.access_token
}

function Move-Ticket([string]$ticketId, [string]$token, [string]$status, [long]$version,
        [string]$reason = $null, [string]$key = $null) {
    if (-not $key) { $key = [guid]::NewGuid().ToString() }
    $body = @{ newStatus = $status; expectedVersion = $version }
    if ($reason) { $body.reason = $reason }
    return Invoke-RestMethod -Method Post -Uri "$gateway/api/v1/tickets/$ticketId/transition" `
        -Headers @{ Authorization = "Bearer $token"; 'Idempotency-Key' = $key } `
        -ContentType 'application/json' -Body ($body | ConvertTo-Json)
}

function Assert-TransitionStatus([string]$ticketId, [string]$token, [string]$status,
        [long]$version, [int]$expected) {
    try {
        $response = Invoke-WebRequest -Method Post `
            -Uri "$gateway/api/v1/tickets/$ticketId/transition" `
            -Headers @{ Authorization = "Bearer $token"; 'Idempotency-Key' = [guid]::NewGuid().ToString() } `
            -ContentType 'application/json' `
            -Body (@{ newStatus = $status; expectedVersion = $version } | ConvertTo-Json)
        $actual = [int]$response.StatusCode
    } catch {
        if (-not $_.Exception.Response) { throw }
        $actual = [int]$_.Exception.Response.StatusCode
    }
    if ($actual -ne $expected) { throw "Transición $status devolvió $actual; se esperaba $expected." }
}

try {
    $client.directAccessGrantsEnabled = $true
    Invoke-RestMethod -Method Put -Uri "$keycloak/admin/realms/helpdesk/clients/$($client.id)" `
        -Headers $management -ContentType 'application/json' -Body ($client | ConvertTo-Json -Depth 30) | Out-Null
    $admin = Get-DemoToken 'admin-demo'
    $employee = Get-DemoToken 'empleado'
    $technician = Get-DemoToken 'tecnico'
    $people = Invoke-RestMethod -Uri "$gateway/api/v1/technicians" `
        -Headers @{ Authorization = "Bearer $admin" }
    $technicianId = ($people | Where-Object displayName -eq 'Demo Tecnico' | Select-Object -First 1).id
    if (-not $technicianId) { throw 'Técnico de prueba no encontrado.' }
    $suffix = [guid]::NewGuid().ToString('N').Substring(0, 8)
    $category = Invoke-RestMethod -Method Post -Uri "$gateway/api/v1/categories" `
        -Headers @{ Authorization = "Bearer $admin" } -ContentType 'application/json' `
        -Body (@{ name = "HU06-$suffix" } | ConvertTo-Json)

    function New-Ticket([string]$label) {
        $created = Invoke-RestMethod -Method Post -Uri "$gateway/api/v1/tickets" `
            -Headers @{ Authorization = "Bearer $employee"; 'Idempotency-Key' = [guid]::NewGuid().ToString() } `
            -ContentType 'application/json' `
            -Body (@{ title = "Ticket HU06 $label $suffix";
                    description = 'Comprobación local del ciclo de atención';
                    categoryId = $category.id; priority = 'HIGH' } | ConvertTo-Json)
        return Invoke-RestMethod -Method Post -Uri "$gateway/api/v1/tickets/$($created.id)/assign" `
            -Headers @{ Authorization = "Bearer $admin"; 'Idempotency-Key' = [guid]::NewGuid().ToString() } `
            -ContentType 'application/json' `
            -Body (@{ assigneeId = $technicianId; expectedVersion = 0 } | ConvertTo-Json)
    }

    $ticket = New-Ticket 'cierre'
    $key = [guid]::NewGuid().ToString()
    $started = Move-Ticket $ticket.id $technician 'IN_PROGRESS' 1 'Investigando' $key
    if ($started.status -ne 'IN_PROGRESS' -or $started.version -ne 2 -or
            $started.history[-1].reason -ne 'Investigando') {
        throw 'Inicio de atención o motivo no guardado.'
    }
    $replayed = Move-Ticket $ticket.id $technician 'IN_PROGRESS' 1 'Investigando' $key
    if ($replayed.version -ne 2 -or $replayed.history.Count -ne $started.history.Count) {
        throw 'El reintento duplicó el historial.'
    }
    Assert-TransitionStatus $ticket.id $technician 'CLOSED' 2 409
    $waiting = Move-Ticket $ticket.id $technician 'WAITING_FOR_USER' 2
    $resumed = Move-Ticket $ticket.id $admin 'IN_PROGRESS' 3
    $resolved = Move-Ticket $ticket.id $technician 'RESOLVED' 4 'Solución aplicada'
    if ($waiting.status -ne 'WAITING_FOR_USER' -or $resumed.status -ne 'IN_PROGRESS' -or
            $resolved.status -ne 'RESOLVED' -or -not $resolved.resolvedAt) {
        throw 'El ciclo técnico no siguió la matriz de estados.'
    }
    $closed = Move-Ticket $ticket.id $employee 'CLOSED' 5
    if ($closed.status -ne 'CLOSED' -or $closed.resolvedAt -ne $resolved.resolvedAt) {
        throw 'Cierre incorrecto o fecha de resolución alterada.'
    }
    Assert-TransitionStatus $ticket.id $employee 'IN_PROGRESS' 6 409

    $reopenTicket = New-Ticket 'reapertura'
    $null = Move-Ticket $reopenTicket.id $technician 'IN_PROGRESS' 1
    $null = Move-Ticket $reopenTicket.id $technician 'RESOLVED' 2
    Assert-TransitionStatus $reopenTicket.id $admin 'IN_PROGRESS' 3 403
    $reopened = Move-Ticket $reopenTicket.id $employee 'IN_PROGRESS' 3 'Sigue fallando'
    if ($reopened.status -ne 'IN_PROGRESS' -or $reopened.resolvedAt) {
        throw 'La reapertura no limpió la fecha de resolución.'
    }
    Write-Host 'HU-06 smoke OK: inicio, espera, reanudación, resolución, cierre, reapertura, motivo, idempotencia, 403 y 409.'
} finally {
    $client.directAccessGrantsEnabled = $originalGrant
    Invoke-RestMethod -Method Put -Uri "$keycloak/admin/realms/helpdesk/clients/$($client.id)" `
        -Headers $management -ContentType 'application/json' -Body ($client | ConvertTo-Json -Depth 30) | Out-Null
}
