$ErrorActionPreference = 'Stop'

if (-not $env:HELPDESK_ADMIN_PASSWORD -or -not $env:HELPDESK_DEMO_PASSWORD) {
    throw 'Define HELPDESK_ADMIN_PASSWORD y HELPDESK_DEMO_PASSWORD para el smoke local.'
}

$keycloak = 'http://localhost:8081'
$gateway = 'http://localhost:8080'
$master = Invoke-RestMethod -Method Post -Uri "$keycloak/realms/master/protocol/openid-connect/token" `
    -ContentType 'application/x-www-form-urlencoded' `
    -Body @{ client_id = 'admin-cli'; grant_type = 'password'; username = 'local-admin'; password = $env:HELPDESK_ADMIN_PASSWORD }
$management = @{ Authorization = "Bearer $($master.access_token)" }
$client = (Invoke-RestMethod -Uri "$keycloak/admin/realms/helpdesk/clients?clientId=helpdesk-spa" `
    -Headers $management)[0]
if (-not $client -or $client.clientId -ne 'helpdesk-spa') { throw 'Cliente helpdesk-spa no encontrado.' }
$originalGrant = $client.directAccessGrantsEnabled
$temporaryUserId = $null
$temporaryUsername = $null

function Get-DemoToken([string]$username) {
    $token = Invoke-RestMethod -Method Post `
        -Uri "$keycloak/realms/helpdesk/protocol/openid-connect/token" `
        -ContentType 'application/x-www-form-urlencoded' `
        -Body @{ client_id = 'helpdesk-spa'; grant_type = 'password'; username = $username; password = $env:HELPDESK_DEMO_PASSWORD }
    return $token.access_token
}

function Assert-HttpStatus([string]$uri, [string]$token, [int]$expected) {
    try {
        $response = Invoke-WebRequest -Uri $uri -Headers @{ Authorization = "Bearer $token" }
        $actual = [int]$response.StatusCode
    } catch {
        if (-not $_.Exception.Response) { throw }
        $actual = [int]$_.Exception.Response.StatusCode
    }
    if ($actual -ne $expected) { throw "Estado $actual en lugar de $expected al consultar $uri" }
}

try {
    $client.directAccessGrantsEnabled = $true
    Invoke-RestMethod -Method Put -Uri "$keycloak/admin/realms/helpdesk/clients/$($client.id)" `
        -Headers $management -ContentType 'application/json' -Body ($client | ConvertTo-Json -Depth 30) | Out-Null

    $adminToken = Get-DemoToken 'admin-demo'
    $employeeToken = Get-DemoToken 'empleado'
    $technicianToken = Get-DemoToken 'tecnico'
    $suffix = [guid]::NewGuid().ToString('N').Substring(0, 8)
    $category = Invoke-RestMethod -Method Post -Uri "$gateway/api/v1/categories" `
        -Headers @{ Authorization = "Bearer $adminToken" } -ContentType 'application/json' `
        -Body (@{ name = "HU04-$suffix" } | ConvertTo-Json)
    $title = "Ticket HU04 $suffix"
    $ticket = Invoke-RestMethod -Method Post -Uri "$gateway/api/v1/tickets" `
        -Headers @{ Authorization = "Bearer $employeeToken"; 'Idempotency-Key' = [guid]::NewGuid().ToString() } `
        -ContentType 'application/json' `
        -Body (@{ title = $title; description = 'Verificación local de consulta y permisos'; categoryId = $category.id; priority = 'HIGH' } | ConvertTo-Json)

    $username = "hu04-$suffix"
    $temporaryUsername = $username
    Invoke-RestMethod -Method Post -Uri "$keycloak/admin/realms/helpdesk/users" `
        -Headers $management -ContentType 'application/json' `
        -Body (@{ username = $username; email = "$username@example.test";
                firstName = 'Prueba'; lastName = 'HU04'; enabled = $true; emailVerified = $true;
                requiredActions = @();
                credentials = @(@{ type = 'password'; value = $env:HELPDESK_DEMO_PASSWORD; temporary = $false }) } |
                ConvertTo-Json -Depth 10) | Out-Null
    $temporaryUser = @(Invoke-RestMethod -Uri "$keycloak/admin/realms/helpdesk/users?username=$username&exact=true" `
            -Headers $management)[0]
    if (-not $temporaryUser) { throw 'No se pudo encontrar el usuario temporal.' }
    $temporaryUserId = $temporaryUser.id
    $employeeRole = Invoke-RestMethod -Uri "$keycloak/admin/realms/helpdesk/roles/EMPLEADO" -Headers $management
    Invoke-RestMethod -Method Post `
        -Uri "$keycloak/admin/realms/helpdesk/users/$temporaryUserId/role-mappings/realm" `
        -Headers $management -ContentType 'application/json' `
        -Body (ConvertTo-Json -InputObject @($employeeRole) -Depth 10) | Out-Null
    $otherEmployeeToken = Get-DemoToken $username

    $detail = Invoke-RestMethod -Uri "$gateway/api/v1/tickets/$($ticket.id)" `
        -Headers @{ Authorization = "Bearer $employeeToken" }
    if ($detail.id -ne $ticket.id -or $detail.history[0].action -ne 'CREATED') {
        throw 'El detalle del solicitante no coincide con el ticket creado.'
    }
    $filter = [uri]::EscapeDataString($title)
    $list = Invoke-RestMethod `
        -Uri "$gateway/api/v1/tickets?q=$filter&status=NEW&priority=HIGH&categoryId=$($category.id)&page=0&size=1" `
        -Headers @{ Authorization = "Bearer $employeeToken" }
    if ($list.total -ne 1 -or $list.items[0].id -ne $ticket.id) {
        throw 'La lista filtrada no devolvió únicamente el ticket esperado.'
    }
    Assert-HttpStatus "$gateway/api/v1/tickets/$($ticket.id)" $otherEmployeeToken 404
    Assert-HttpStatus "$gateway/api/v1/tickets/$($ticket.id)" $technicianToken 404
    Assert-HttpStatus "$gateway/api/v1/tickets/$($ticket.id)" $adminToken 200
    Write-Host "HU-04 smoke OK: ticket $($ticket.id), lista filtrada, 404 ajeno y acceso ADMIN."
} finally {
    try {
        if (-not $temporaryUserId -and $temporaryUsername) {
            $temporaryUser = (Invoke-RestMethod `
                -Uri "$keycloak/admin/realms/helpdesk/users?username=$temporaryUsername&exact=true" `
                -Headers $management)[0]
            $temporaryUserId = $temporaryUser.id
        }
        if ($temporaryUserId) {
            Invoke-RestMethod -Method Delete -Uri "$keycloak/admin/realms/helpdesk/users/$temporaryUserId" `
                -Headers $management | Out-Null
        }
    } finally {
        $client.directAccessGrantsEnabled = $originalGrant
        Invoke-RestMethod -Method Put -Uri "$keycloak/admin/realms/helpdesk/clients/$($client.id)" `
            -Headers $management -ContentType 'application/json' -Body ($client | ConvertTo-Json -Depth 30) | Out-Null
    }
}
