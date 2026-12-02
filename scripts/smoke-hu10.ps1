$ErrorActionPreference = 'Stop'
if (-not $env:HELPDESK_ADMIN_PASSWORD -or -not $env:HELPDESK_DEMO_PASSWORD) {
    throw 'Define HELPDESK_ADMIN_PASSWORD y HELPDESK_DEMO_PASSWORD.'
}
$keycloak = 'http://localhost:8081'
$gateway = 'http://localhost:8080'
$policyUrl = "$gateway/api/v1/sla-policies"

function Get-MasterToken {
    $result = Invoke-RestMethod -Method Post -Uri "$keycloak/realms/master/protocol/openid-connect/token" `
        -ContentType 'application/x-www-form-urlencoded' `
        -Body @{ client_id = 'admin-cli'; grant_type = 'password'; username = 'local-admin';
                 password = $env:HELPDESK_ADMIN_PASSWORD }
    return $result.access_token
}
function Get-DemoToken([string]$username) {
    $result = Invoke-RestMethod -Method Post -Uri "$keycloak/realms/helpdesk/protocol/openid-connect/token" `
        -ContentType 'application/x-www-form-urlencoded' `
        -Body @{ client_id = 'helpdesk-spa'; grant_type = 'password'; username = $username;
                 password = $env:HELPDESK_DEMO_PASSWORD }
    return $result.access_token
}
function Assert-Status([string]$method, [string]$uri, [string]$token, $body, [int]$expected) {
    try {
        $parameters = @{ Method = $method; Uri = $uri; Headers = @{ Authorization = "Bearer $token" } }
        if ($null -ne $body) {
            $parameters.ContentType = 'application/json'
            $parameters.Body = $body | ConvertTo-Json
        }
        $actual = [int](Invoke-WebRequest @parameters).StatusCode
    } catch {
        if (-not $_.Exception.Response) { throw }
        $actual = [int]$_.Exception.Response.StatusCode
    }
    if ($actual -ne $expected) { throw "$method $uri devolvió $actual; se esperaba $expected." }
}
function New-Ticket([string]$employee, [string]$categoryId, [string]$suffix) {
    return Invoke-RestMethod -Method Post -Uri "$gateway/api/v1/tickets" `
        -Headers @{ Authorization = "Bearer $employee"; 'Idempotency-Key' = [guid]::NewGuid().ToString() } `
        -ContentType 'application/json' `
        -Body (@{ title = "SLA HU10 $suffix"; description = 'Comprobación local de plazos SLA';
                categoryId = $categoryId; priority = 'HIGH' } | ConvertTo-Json)
}
function Minutes([string]$start, [string]$end) {
    $elapsed = [DateTimeOffset]::Parse($end) - [DateTimeOffset]::Parse($start)
    return [int]$elapsed.TotalMinutes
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
        -Headers $management -ContentType 'application/json' -Body ($client | ConvertTo-Json -Depth 30) | Out-Null
    $admin = Get-DemoToken 'admin-demo'
    $employee = Get-DemoToken 'empleado'
    $adminHeaders = @{ Authorization = "Bearer $admin" }
    $policies = Invoke-RestMethod -Uri $policyUrl -Headers $adminHeaders
    if (@($policies).Count -ne 4) { throw 'Se esperaban cuatro prioridades precargadas.' }
    $originalPolicy = $policies | Where-Object priority -eq 'HIGH' | Select-Object -First 1
    if (-not $originalPolicy) { throw 'Falta la política HIGH inicial.' }
    Assert-Status 'Get' $policyUrl $employee $null 403
    Assert-Status 'Put' "$policyUrl/HIGH" $employee `
        @{ responseMinutes = 2; resolutionMinutes = 5 } 403
    Assert-Status 'Put' "$policyUrl/HIGH" $admin `
        @{ responseMinutes = 0; resolutionMinutes = 5 } 400
    Assert-Status 'Put' "$policyUrl/HIGH" $admin `
        @{ responseMinutes = -1; resolutionMinutes = 5 } 400
    Assert-Status 'Put' "$policyUrl/HIGH" $admin `
        @{ responseMinutes = 6; resolutionMinutes = 5 } 400

    $suffix = [guid]::NewGuid().ToString('N').Substring(0, 8)
    $category = Invoke-RestMethod -Method Post -Uri "$gateway/api/v1/categories" `
        -Headers $adminHeaders -ContentType 'application/json' `
        -Body (@{ name = "HU10-$suffix" } | ConvertTo-Json)
    $oldTicket = New-Ticket $employee $category.id "antes-$suffix"
    $oldDetail = Invoke-RestMethod -Uri "$gateway/api/v1/tickets/$($oldTicket.id)" `
        -Headers @{ Authorization = "Bearer $employee" }
    $updated = Invoke-RestMethod -Method Put -Uri "$policyUrl/HIGH" -Headers $adminHeaders `
        -ContentType 'application/json' `
        -Body (@{ responseMinutes = 2; resolutionMinutes = 5 } | ConvertTo-Json)
    if ($updated.responseMinutes -ne 2 -or $updated.resolutionMinutes -ne 5) {
        throw 'La política no reflejó los nuevos plazos.'
    }
    $newTicket = New-Ticket $employee $category.id "despues-$suffix"
    $newDetail = Invoke-RestMethod -Uri "$gateway/api/v1/tickets/$($newTicket.id)" `
        -Headers @{ Authorization = "Bearer $employee" }
    $oldAgain = Invoke-RestMethod -Uri "$gateway/api/v1/tickets/$($oldTicket.id)" `
        -Headers @{ Authorization = "Bearer $employee" }
    if ($oldAgain.responseDueAt -ne $oldDetail.responseDueAt -or
            $oldAgain.resolutionDueAt -ne $oldDetail.resolutionDueAt) {
        throw 'Cambió el snapshot del ticket anterior.'
    }
    if ((Minutes $newDetail.createdAt $newDetail.responseDueAt) -ne 2 -or
            (Minutes $newDetail.createdAt $newDetail.resolutionDueAt) -ne 5) {
        throw 'El ticket nuevo no usó la política actualizada.'
    }
    Write-Host 'HU-10 smoke OK: ADMIN, validación, cuatro políticas y snapshot de tickets.'
} finally {
    try {
        if ($originalPolicy) {
            $admin = Get-DemoToken 'admin-demo'
            Invoke-RestMethod -Method Put -Uri "$policyUrl/HIGH" `
                -Headers @{ Authorization = "Bearer $admin" } -ContentType 'application/json' `
                -Body (@{ responseMinutes = $originalPolicy.responseMinutes;
                         resolutionMinutes = $originalPolicy.resolutionMinutes } | ConvertTo-Json) | Out-Null
        }
    } finally {
        $client.directAccessGrantsEnabled = $originalGrant
        $management = @{ Authorization = "Bearer $(Get-MasterToken)" }
        Invoke-RestMethod -Method Put -Uri "$keycloak/admin/realms/helpdesk/clients/$($client.id)" `
            -Headers $management -ContentType 'application/json' -Body ($client | ConvertTo-Json -Depth 30) | Out-Null
    }
}
