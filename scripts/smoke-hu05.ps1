$ErrorActionPreference = 'Stop'
foreach ($name in @('HELPDESK_ADMIN_PASSWORD', 'HELPDESK_DEMO_PASSWORD', 'HELPDESK_DIRECTORY_CLIENT_SECRET')) {
    if (-not [Environment]::GetEnvironmentVariable($name)) { throw "Define $name." }
}

$keycloak = 'http://localhost:8081'
$gateway = 'http://localhost:8080'
$master = Invoke-RestMethod -Method Post -Uri "$keycloak/realms/master/protocol/openid-connect/token" `
    -ContentType 'application/x-www-form-urlencoded' `
    -Body @{ client_id = 'admin-cli'; grant_type = 'password'; username = 'local-admin'; password = $env:HELPDESK_ADMIN_PASSWORD }
$management = @{ Authorization = "Bearer $($master.access_token)" }
$client = (Invoke-RestMethod -Uri "$keycloak/admin/realms/helpdesk/clients?clientId=helpdesk-spa" -Headers $management)[0]
if (-not $client) { throw 'Cliente helpdesk-spa no encontrado.' }
$originalGrant = $client.directAccessGrantsEnabled
$temporaryUserId = $null
$temporaryUsername = $null
$disabledUserId = $null

function Get-DemoToken([string]$username) {
    $token = Invoke-RestMethod -Method Post -Uri "$keycloak/realms/helpdesk/protocol/openid-connect/token" `
        -ContentType 'application/x-www-form-urlencoded' `
        -Body @{ client_id = 'helpdesk-spa'; grant_type = 'password'; username = $username; password = $env:HELPDESK_DEMO_PASSWORD }
    return $token.access_token
}

function Assert-PostStatus([string]$uri, [hashtable]$headers, [string]$body, [int]$expected) {
    try {
        $response = Invoke-WebRequest -Method Post -Uri $uri -Headers $headers -ContentType 'application/json' -Body $body
        $actual = [int]$response.StatusCode
    } catch {
        if (-not $_.Exception.Response) { throw }
        $actual = [int]$_.Exception.Response.StatusCode
    }
    if ($actual -ne $expected) { throw "POST $uri devolvió $actual, se esperaba $expected." }
}

try {
    $directoryToken = Invoke-RestMethod -Method Post -Uri "$keycloak/realms/helpdesk/protocol/openid-connect/token" `
        -ContentType 'application/x-www-form-urlencoded' `
        -Body @{ client_id = 'helpdesk-directory'; client_secret = $env:HELPDESK_DIRECTORY_CLIENT_SECRET;
                grant_type = 'client_credentials'; scope = 'kc-admin-api' }
    $directoryUsers = Invoke-RestMethod -Uri "$keycloak/admin/realms/helpdesk/roles/TECNICO/users" `
            -Headers @{ Authorization = "Bearer $($directoryToken.access_token)" }
    if (-not ($directoryUsers | Where-Object username -eq 'tecnico')) { throw 'El cliente de directorio no puede leer técnicos.' }

    $client.directAccessGrantsEnabled = $true
    Invoke-RestMethod -Method Put -Uri "$keycloak/admin/realms/helpdesk/clients/$($client.id)" `
        -Headers $management -ContentType 'application/json' -Body ($client | ConvertTo-Json -Depth 30) | Out-Null
    $adminToken = Get-DemoToken 'admin-demo'
    $employeeToken = Get-DemoToken 'empleado'
    $technicianToken = Get-DemoToken 'tecnico'
    $suffix = [guid]::NewGuid().ToString('N').Substring(0, 8)
    $temporaryUsername = "hu05-$suffix"
    Invoke-RestMethod -Method Post -Uri "$keycloak/admin/realms/helpdesk/users" `
        -Headers $management -ContentType 'application/json' `
        -Body (@{ username = $temporaryUsername; firstName = 'Prueba'; lastName = 'HU05'; enabled = $true;
                emailVerified = $true; requiredActions = @();
                credentials = @(@{ type = 'password'; value = $env:HELPDESK_DEMO_PASSWORD; temporary = $false }) } |
                ConvertTo-Json -Depth 10) | Out-Null
    $temporaryUserId = (Invoke-RestMethod `
            -Uri "$keycloak/admin/realms/helpdesk/users?username=$temporaryUsername&exact=true" `
            -Headers $management)[0].id
    $role = Invoke-RestMethod -Uri "$keycloak/admin/realms/helpdesk/roles/TECNICO" -Headers $management
    Invoke-RestMethod -Method Post `
        -Uri "$keycloak/admin/realms/helpdesk/users/$temporaryUserId/role-mappings/realm" `
        -Headers $management -ContentType 'application/json' `
        -Body (ConvertTo-Json -InputObject @($role) -Depth 10) | Out-Null
    $disabledUsername = "hu05-disabled-$suffix"
    Invoke-RestMethod -Method Post -Uri "$keycloak/admin/realms/helpdesk/users" `
        -Headers $management -ContentType 'application/json' `
        -Body (@{ username = $disabledUsername; enabled = $false } | ConvertTo-Json) | Out-Null
    $disabledUserId = (Invoke-RestMethod `
            -Uri "$keycloak/admin/realms/helpdesk/users?username=$disabledUsername&exact=true" `
            -Headers $management)[0].id
    Invoke-RestMethod -Method Post `
        -Uri "$keycloak/admin/realms/helpdesk/users/$disabledUserId/role-mappings/realm" `
        -Headers $management -ContentType 'application/json' `
        -Body (ConvertTo-Json -InputObject @($role) -Depth 10) | Out-Null

    $technicians = Invoke-RestMethod -Uri "$gateway/api/v1/technicians" `
            -Headers @{ Authorization = "Bearer $adminToken" }
    $first = @($technicians | Where-Object displayName -eq 'Demo Tecnico')[0]
    $second = @($technicians | Where-Object id -eq $temporaryUserId)[0]
    if (-not $first -or -not $second) { throw 'La lista administrativa no contiene los dos técnicos activos.' }
    if ($technicians | Where-Object id -eq $disabledUserId) {
        throw 'La lista administrativa incluyó un técnico deshabilitado.'
    }

    $category = Invoke-RestMethod -Method Post -Uri "$gateway/api/v1/categories" `
        -Headers @{ Authorization = "Bearer $adminToken" } -ContentType 'application/json' `
        -Body (@{ name = "HU05-$suffix" } | ConvertTo-Json)
    $ticket = Invoke-RestMethod -Method Post -Uri "$gateway/api/v1/tickets" `
        -Headers @{ Authorization = "Bearer $employeeToken"; 'Idempotency-Key' = [guid]::NewGuid().ToString() } `
        -ContentType 'application/json' `
        -Body (@{ title = "Ticket HU05 $suffix"; description = 'Verificación local de asignación administrativa';
                categoryId = $category.id; priority = 'HIGH' } | ConvertTo-Json)
    $uri = "$gateway/api/v1/tickets/$($ticket.id)/assign"
    $firstBody = @{ assigneeId = $first.id; expectedVersion = 0 } | ConvertTo-Json
    $headers = @{ Authorization = "Bearer $adminToken"; 'Idempotency-Key' = [guid]::NewGuid().ToString() }
    $assigned = Invoke-RestMethod -Method Post -Uri $uri -Headers $headers -ContentType 'application/json' -Body $firstBody
    if ($assigned.status -ne 'ASSIGNED' -or $assigned.assigneeId -ne $first.id -or $assigned.version -ne 1) {
        throw 'La primera asignación no guardó estado, técnico y versión.'
    }
    $replayed = Invoke-RestMethod -Method Post -Uri $uri -Headers $headers -ContentType 'application/json' -Body $firstBody
    if ($replayed.version -ne 1 -or $replayed.history.Count -ne $assigned.history.Count) {
        throw 'El reintento idempotente modificó el ticket.'
    }
    Assert-PostStatus $uri $headers (@{ assigneeId = $second.id; expectedVersion = 0 } | ConvertTo-Json) 409
    $headers['Idempotency-Key'] = [guid]::NewGuid().ToString()
    Assert-PostStatus $uri $headers $firstBody 409
    $headers['Idempotency-Key'] = [guid]::NewGuid().ToString()
    Assert-PostStatus $uri $headers (@{ assigneeId = [guid]::NewGuid().ToString(); expectedVersion = 1 } | ConvertTo-Json) 422
    $headers['Idempotency-Key'] = [guid]::NewGuid().ToString()
    $reassigned = Invoke-RestMethod -Method Post -Uri $uri -Headers $headers -ContentType 'application/json' `
        -Body (@{ assigneeId = $second.id; expectedVersion = 1 } | ConvertTo-Json)
    if ($reassigned.status -ne 'ASSIGNED' -or $reassigned.version -ne 2 -or
            -not ($reassigned.history | Where-Object { $_.action -eq 'REASSIGNED' -and $_.oldValue -eq $first.id -and $_.newValue -eq $second.id })) {
        throw 'La reasignación no preservó estado e historial.'
    }
    $headers['Authorization'] = "Bearer $technicianToken"
    $headers['Idempotency-Key'] = [guid]::NewGuid().ToString()
    Assert-PostStatus $uri $headers (@{ assigneeId = $first.id; expectedVersion = 2 } | ConvertTo-Json) 403
    Write-Host 'HU-05 smoke OK: Keycloak, técnico deshabilitado filtrado, asignación, reasignación, idempotencia, 409, 422 y 403.'
} finally {
    try {
        if ($disabledUserId) {
            Invoke-RestMethod -Method Delete -Uri "$keycloak/admin/realms/helpdesk/users/$disabledUserId" `
                -Headers $management | Out-Null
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
