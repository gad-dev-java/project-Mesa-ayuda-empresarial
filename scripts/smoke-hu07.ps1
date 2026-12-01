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
function Add-Comment([string]$ticketId, [string]$token, [string]$body,
        [string]$visibility, [string]$key) {
    return Invoke-RestMethod -Method Post -Uri "$gateway/api/v1/tickets/$ticketId/comments" `
        -Headers @{ Authorization = "Bearer $token"; 'Idempotency-Key' = $key } `
        -ContentType 'application/json' `
        -Body (@{ body = $body; visibility = $visibility } | ConvertTo-Json)
}
function Assert-Status([string]$ticketId, [string]$token, [string]$body,
        [string]$visibility, [int]$expected) {
    try {
        $response = Invoke-WebRequest -Method Post -Uri "$gateway/api/v1/tickets/$ticketId/comments" `
            -Headers @{ Authorization = "Bearer $token"; 'Idempotency-Key' = [guid]::NewGuid().ToString() } `
            -ContentType 'application/json' `
            -Body (@{ body = $body; visibility = $visibility } | ConvertTo-Json)
        $actual = [int]$response.StatusCode
    } catch {
        if (-not $_.Exception.Response) { throw }
        $actual = [int]$_.Exception.Response.StatusCode
    }
    if ($actual -ne $expected) { throw "Comentario devolvió $actual; se esperaba $expected." }
}
try {
    $client.directAccessGrantsEnabled = $true
    Invoke-RestMethod -Method Put -Uri "$keycloak/admin/realms/helpdesk/clients/$($client.id)" `
        -Headers $management -ContentType 'application/json' -Body ($client | ConvertTo-Json -Depth 30) | Out-Null
    $admin = Get-DemoToken 'admin-demo'
    $employee = Get-DemoToken 'empleado'
    $technician = Get-DemoToken 'tecnico'
    $technicians = Invoke-RestMethod -Uri "$gateway/api/v1/technicians" `
        -Headers @{ Authorization = "Bearer $admin" }
    $technicianId = ($technicians | Where-Object displayName -eq 'Demo Tecnico' | Select-Object -First 1).id
    if (-not $technicianId) { throw 'Técnico de prueba no encontrado.' }
    $suffix = [guid]::NewGuid().ToString('N').Substring(0, 8)
    $category = Invoke-RestMethod -Method Post -Uri "$gateway/api/v1/categories" `
        -Headers @{ Authorization = "Bearer $admin" } -ContentType 'application/json' `
        -Body (@{ name = "HU07-$suffix" } | ConvertTo-Json)
    $ticket = Invoke-RestMethod -Method Post -Uri "$gateway/api/v1/tickets" `
        -Headers @{ Authorization = "Bearer $employee"; 'Idempotency-Key' = [guid]::NewGuid().ToString() } `
        -ContentType 'application/json' `
        -Body (@{ title = "Ticket HU07 $suffix"; description = 'Comprobación local de conversación';
                categoryId = $category.id; priority = 'HIGH' } | ConvertTo-Json)
    $assigned = Invoke-RestMethod -Method Post -Uri "$gateway/api/v1/tickets/$($ticket.id)/assign" `
        -Headers @{ Authorization = "Bearer $admin"; 'Idempotency-Key' = [guid]::NewGuid().ToString() } `
        -ContentType 'application/json' `
        -Body (@{ assigneeId = $technicianId; expectedVersion = 0 } | ConvertTo-Json)
    $id = $assigned.id
    $key = [guid]::NewGuid().ToString()
    $first = Add-Comment $id $employee 'Necesito ayuda' 'PUBLIC' $key
    $repeated = Add-Comment $id $employee 'Necesito ayuda' 'PUBLIC' $key
    if ($first.id -ne $repeated.id) { throw 'El reintento creó otro comentario.' }
    Assert-Status $id $employee 'Reservado' 'INTERNAL' 403
    Assert-Status $id $employee '  ' 'PUBLIC' 400
    $note = Add-Comment $id $technician 'Diagnóstico privado' 'INTERNAL' ([guid]::NewGuid().ToString())
    $before = Invoke-RestMethod -Uri "$gateway/api/v1/tickets/$id" -Headers @{ Authorization = "Bearer $employee" }
    if ($before.firstRespondedAt -or $before.comments.Count -ne 1) {
        throw 'La nota interna se expuso o inició el reloj de primera respuesta.'
    }
    $response = Add-Comment $id $technician 'Respuesta pública' 'PUBLIC' ([guid]::NewGuid().ToString())
    $employeeView = Invoke-RestMethod -Uri "$gateway/api/v1/tickets/$id" -Headers @{ Authorization = "Bearer $employee" }
    $techView = Invoke-RestMethod -Uri "$gateway/api/v1/tickets/$id" -Headers @{ Authorization = "Bearer $technician" }
    if (-not $employeeView.firstRespondedAt -or $employeeView.comments.Count -ne 2 -or
            $techView.comments.Count -ne 3 -or $employeeView.comments.id -contains $note.id -or
            $employeeView.comments.id -notcontains $response.id) {
        throw 'Primera respuesta o visibilidad de comentarios incorrecta.'
    }
    Write-Host 'HU-07 smoke OK: conversación, nota privada, primera respuesta, idempotencia, 400 y 403.'
} finally {
    $client.directAccessGrantsEnabled = $originalGrant
    Invoke-RestMethod -Method Put -Uri "$keycloak/admin/realms/helpdesk/clients/$($client.id)" `
        -Headers $management -ContentType 'application/json' -Body ($client | ConvertTo-Json -Depth 30) | Out-Null
}
