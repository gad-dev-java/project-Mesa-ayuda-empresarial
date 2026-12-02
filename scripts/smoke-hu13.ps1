$ErrorActionPreference = 'Stop'
if (-not $env:HELPDESK_ADMIN_PASSWORD -or -not $env:HELPDESK_DEMO_PASSWORD) {
    throw 'Define HELPDESK_ADMIN_PASSWORD y HELPDESK_DEMO_PASSWORD.'
}
$keycloak = 'http://localhost:8081'
$gateway = 'http://localhost:8080'

function Get-Token([string]$realm, [string]$client, [string]$user, [string]$password) {
    (Invoke-RestMethod -Method Post -Uri "$keycloak/realms/$realm/protocol/openid-connect/token" `
        -ContentType 'application/x-www-form-urlencoded' `
        -Body @{ client_id = $client; grant_type = 'password'; username = $user;
                 password = $password }).access_token
}
function Get-Detail([string]$id, [string]$token) {
    Invoke-RestMethod -Uri "$gateway/api/v1/tickets/$id" `
        -Headers @{ Authorization = "Bearer $token" }
}
function Add-Comment([string]$id, [string]$token, [string]$body,
        [string]$visibility, [string]$key) {
    Invoke-RestMethod -Method Post -Uri "$gateway/api/v1/tickets/$id/comments" `
        -Headers @{ Authorization = "Bearer $token"; 'Idempotency-Key' = $key } `
        -ContentType 'application/json' `
        -Body (@{ body = $body; visibility = $visibility } | ConvertTo-Json)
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
    $technician = Get-Token 'helpdesk' 'helpdesk-spa' 'tecnico' $env:HELPDESK_DEMO_PASSWORD
    $technicians = Invoke-RestMethod -Uri "$gateway/api/v1/technicians" `
        -Headers @{ Authorization = "Bearer $admin" }
    $technicianId = ($technicians | Where-Object displayName -eq 'Demo Tecnico' |
        Select-Object -First 1).id
    if (-not $technicianId) { throw 'Técnico de prueba no encontrado.' }
    $suffix = [guid]::NewGuid().ToString('N').Substring(0, 8)
    $category = Invoke-RestMethod -Method Post -Uri "$gateway/api/v1/categories" `
        -Headers @{ Authorization = "Bearer $admin" } -ContentType 'application/json' `
        -Body (@{ name = "HU13-$suffix" } | ConvertTo-Json)
    $ticket = Invoke-RestMethod -Method Post -Uri "$gateway/api/v1/tickets" `
        -Headers @{ Authorization = "Bearer $employee"; 'Idempotency-Key' = [guid]::NewGuid().ToString() } `
        -ContentType 'application/json' `
        -Body (@{ title = "Historial HU13 $suffix"; description = 'Prueba de historial auditable';
                categoryId = $category.id; priority = 'MEDIUM' } | ConvertTo-Json)
    try {
        Get-Detail $ticket.id $technician | Out-Null
        throw 'Un técnico ajeno pudo leer el ticket.'
    } catch {
        if (-not $_.Exception.Response -or [int]$_.Exception.Response.StatusCode -ne 404) { throw }
    }
    $assigned = Invoke-RestMethod -Method Post -Uri "$gateway/api/v1/tickets/$($ticket.id)/assign" `
        -Headers @{ Authorization = "Bearer $admin"; 'Idempotency-Key' = [guid]::NewGuid().ToString() } `
        -ContentType 'application/json' `
        -Body (@{ assigneeId = $technicianId; expectedVersion = 0 } | ConvertTo-Json)
    $transitioned = Invoke-RestMethod -Method Post -Uri "$gateway/api/v1/tickets/$($ticket.id)/transition" `
        -Headers @{ Authorization = "Bearer $technician"; 'Idempotency-Key' = [guid]::NewGuid().ToString() } `
        -ContentType 'application/json' `
        -Body (@{ newStatus = 'IN_PROGRESS'; reason = 'Atención iniciada';
                expectedVersion = $assigned.version } | ConvertTo-Json)
    if ($transitioned.status -ne 'IN_PROGRESS') { throw 'No se guardó la transición.' }
    $note = Add-Comment $ticket.id $technician 'Diagnóstico privado' 'INTERNAL' `
        ([guid]::NewGuid().ToString())
    $key = [guid]::NewGuid().ToString()
    $response = Add-Comment $ticket.id $technician 'Primera respuesta pública' 'PUBLIC' $key
    $repeated = Add-Comment $ticket.id $technician 'Primera respuesta pública' 'PUBLIC' $key
    if ($response.id -ne $repeated.id) { throw 'El reintento creó un comentario duplicado.' }
    $employeeView = Get-Detail $ticket.id $employee
    $techView = Get-Detail $ticket.id $technician
    $expectedPublic = @('CREATED', 'ASSIGNED', 'STATUS_CHANGED', 'FIRST_RESPONSE')
    $publicActions = @($employeeView.history | ForEach-Object action)
    if (($publicActions -join ',') -ne ($expectedPublic -join ',')) {
        throw "Historial público inesperado: $($publicActions -join ',')."
    }
    if (@($techView.history | Where-Object action -eq 'INTERNAL_NOTE_ADDED').Count -ne 1 -or
            @($employeeView.history | Where-Object action -eq 'INTERNAL_NOTE_ADDED').Count -ne 0 -or
            @($employeeView.comments | Where-Object id -eq $note.id).Count -ne 0 -or
            @($techView.history | Where-Object action -eq 'FIRST_RESPONSE').Count -ne 1 -or
            @($techView.history).Count -ne 5) {
        throw 'Visibilidad, primera respuesta o idempotencia del historial incorrecta.'
    }
    Write-Host "HU-13 smoke OK. Ticket: $($ticket.id)"
} finally {
    $client.directAccessGrantsEnabled = $originalGrant
    Invoke-RestMethod -Method Put -Uri "$keycloak/admin/realms/helpdesk/clients/$($client.id)" `
        -Headers $management -ContentType 'application/json' `
        -Body ($client | ConvertTo-Json -Depth 30) | Out-Null
}
