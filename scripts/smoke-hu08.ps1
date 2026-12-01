$ErrorActionPreference = 'Stop'
if (-not $env:HELPDESK_ADMIN_PASSWORD -or -not $env:HELPDESK_DEMO_PASSWORD) {
    throw 'Define HELPDESK_ADMIN_PASSWORD y HELPDESK_DEMO_PASSWORD.'
}
$profile = 'helpdesk-hu01'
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
$brokerStopped = $false

function Get-DemoToken([string]$username) {
    $token = Invoke-RestMethod -Method Post -Uri "$keycloak/realms/helpdesk/protocol/openid-connect/token" `
        -ContentType 'application/x-www-form-urlencoded' `
        -Body @{ client_id = 'helpdesk-spa'; grant_type = 'password'; username = $username; password = $env:HELPDESK_DEMO_PASSWORD }
    return $token.access_token
}
function Get-Inbox([string]$token) {
    return Invoke-RestMethod -Uri "$gateway/api/v1/notifications?size=100" `
        -Headers @{ Authorization = "Bearer $token" }
}
function Wait-Notification([string]$token, [string]$ticketId, [string]$type) {
    for ($attempt = 0; $attempt -lt 40; $attempt++) {
        $found = @( (Get-Inbox $token).items | Where-Object { $_.ticketId -eq $ticketId -and $_.type -eq $type } )
        if ($found.Count -gt 0) { return $found[0] }
        Start-Sleep -Seconds 2
    }
    throw "No llegó $type para ticket $ticketId."
}
function New-Ticket([string]$employee, [string]$categoryId, [string]$label) {
    return Invoke-RestMethod -Method Post -Uri "$gateway/api/v1/tickets" `
        -Headers @{ Authorization = "Bearer $employee"; 'Idempotency-Key' = [guid]::NewGuid().ToString() } `
        -ContentType 'application/json' `
        -Body (@{ title = "HU08 $label"; description = 'Comprobación de publicación asíncrona';
                categoryId = $categoryId; priority = 'HIGH' } | ConvertTo-Json)
}
function Add-Comment([string]$ticketId, [string]$token, [string]$visibility) {
    return Invoke-RestMethod -Method Post -Uri "$gateway/api/v1/tickets/$ticketId/comments" `
        -Headers @{ Authorization = "Bearer $token"; 'Idempotency-Key' = [guid]::NewGuid().ToString() } `
        -ContentType 'application/json' `
        -Body (@{ body = 'Comentario de prueba HU08'; visibility = $visibility } | ConvertTo-Json)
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
        -Body (@{ name = "HU08-$suffix" } | ConvertTo-Json)
    $ticket = New-Ticket $employee $category.id "flujo-$suffix"
    $createdNotification = Wait-Notification $employee $ticket.id 'TicketCreated'
    $queue = Invoke-RestMethod -Uri "$gateway/api/v1/tickets?size=100" `
        -Headers @{ Authorization = "Bearer $admin" }
    if (@($queue.items | Where-Object id -eq $ticket.id).Count -ne 1) {
        throw 'El ticket nuevo no aparece en la cola del administrador.'
    }
    $assigned = Invoke-RestMethod -Method Post -Uri "$gateway/api/v1/tickets/$($ticket.id)/assign" `
        -Headers @{ Authorization = "Bearer $admin"; 'Idempotency-Key' = [guid]::NewGuid().ToString() } `
        -ContentType 'application/json' `
        -Body (@{ assigneeId = $technicianId; expectedVersion = 0 } | ConvertTo-Json)
    $null = Wait-Notification $technician $ticket.id 'TicketAssigned'

    $beforeNote = @( (Get-Inbox $employee).items | Where-Object ticketId -eq $ticket.id ).Count
    $null = Add-Comment $ticket.id $technician 'INTERNAL'
    Start-Sleep -Seconds 3
    $afterNote = @( (Get-Inbox $employee).items | Where-Object ticketId -eq $ticket.id ).Count
    if ($afterNote -ne $beforeNote) { throw 'La nota interna notificó al solicitante.' }
    $null = Add-Comment $ticket.id $technician 'PUBLIC'
    $null = Wait-Notification $employee $ticket.id 'PublicCommentAdded'
    $started = Invoke-RestMethod -Method Post -Uri "$gateway/api/v1/tickets/$($ticket.id)/transition" `
        -Headers @{ Authorization = "Bearer $technician"; 'Idempotency-Key' = [guid]::NewGuid().ToString() } `
        -ContentType 'application/json' `
        -Body (@{ newStatus = 'IN_PROGRESS'; expectedVersion = $assigned.version } | ConvertTo-Json)
    $resolved = Invoke-RestMethod -Method Post -Uri "$gateway/api/v1/tickets/$($ticket.id)/transition" `
        -Headers @{ Authorization = "Bearer $technician"; 'Idempotency-Key' = [guid]::NewGuid().ToString() } `
        -ContentType 'application/json' `
        -Body (@{ newStatus = 'RESOLVED'; expectedVersion = $started.version } | ConvertTo-Json)
    if ($resolved.status -ne 'RESOLVED') { throw 'No se resolvió el ticket.' }
    $null = Wait-Notification $employee $ticket.id 'TicketStatusChanged'
    $statusCount = 0
    for ($attempt = 0; $attempt -lt 30; $attempt++) {
        $statusCount = @((Get-Inbox $employee).items | Where-Object {
            $_.ticketId -eq $ticket.id -and $_.type -eq 'TicketStatusChanged'
        }).Count
        if ($statusCount -ge 2) { break }
        Start-Sleep -Seconds 2
    }
    if ($statusCount -ne 2) { throw 'Falta la notificación de resolución.' }

    try {
        Invoke-WebRequest -Method Patch `
            -Uri "$gateway/api/v1/notifications/$($createdNotification.id)/read" `
            -Headers @{ Authorization = "Bearer $technician" } | Out-Null
        throw 'Un técnico marcó una notificación ajena.'
    } catch {
        if (-not $_.Exception.Response -or [int]$_.Exception.Response.StatusCode -ne 404) { throw }
    }
    Invoke-RestMethod -Method Patch -Uri "$gateway/api/v1/notifications/$($createdNotification.id)/read" `
        -Headers @{ Authorization = "Bearer $employee" } | Out-Null
    $read = (Get-Inbox $employee).items | Where-Object id -eq $createdNotification.id
    if (-not $read.readAt) { throw 'No se marcó como leída.' }

    $query = "SELECT payload::text FROM outbox_event WHERE ticket_id = '$($ticket.id)' AND event_type = 'TicketCreated' LIMIT 1"
    $payload = kubectl --context $profile exec deployment/helpdesk-postgres -- `
        psql -U helpdesk -d ticket -Atqc $query
    if ($LASTEXITCODE -ne 0 -or -not $payload) { throw 'No se pudo recuperar el evento del outbox.' }
    $payload | kubectl --context $profile exec -i deployment/helpdesk-kafka -- `
        /opt/kafka/bin/kafka-console-producer.sh --bootstrap-server localhost:9092 --topic ticket.events.v1
    if ($LASTEXITCODE -ne 0) { throw 'No se pudo repetir el evento Kafka.' }
    Start-Sleep -Seconds 3
    if (@((Get-Inbox $employee).items | Where-Object { $_.ticketId -eq $ticket.id -and $_.type -eq 'TicketCreated' }).Count -ne 1) {
        throw 'Kafka duplicado creó otra notificación.'
    }

    kubectl --context $profile scale deployment/helpdesk-kafka --replicas=0
    if ($LASTEXITCODE -ne 0) { throw 'No se pudo detener Kafka.' }
    $brokerStopped = $true
    kubectl --context $profile wait --for=delete pod -l app=helpdesk-kafka --timeout=120s
    if ($LASTEXITCODE -ne 0) { throw 'Kafka no se detuvo.' }
    $delayed = New-Ticket $employee $category.id "sin-broker-$suffix"
    $pendingQuery = "SELECT count(*) FROM outbox_event WHERE ticket_id = '$($delayed.id)' AND published_at IS NULL"
    $pending = kubectl --context $profile exec deployment/helpdesk-postgres -- `
        psql -U helpdesk -d ticket -Atqc $pendingQuery
    if ($LASTEXITCODE -ne 0 -or [int]$pending -ne 1) { throw 'El ticket no conservó el outbox pendiente.' }
    kubectl --context $profile scale deployment/helpdesk-kafka --replicas=1
    if ($LASTEXITCODE -ne 0) { throw 'No se pudo reiniciar Kafka.' }
    $brokerStopped = $false
    kubectl --context $profile rollout status deployment/helpdesk-kafka --timeout=180s
    if ($LASTEXITCODE -ne 0) { throw 'Kafka no volvió a estar listo.' }
    kubectl --context $profile exec deployment/helpdesk-kafka -- /opt/kafka/bin/kafka-topics.sh `
        --bootstrap-server localhost:9092 --create --if-not-exists `
        --topic ticket.events.v1 --partitions 1 --replication-factor 1
    if ($LASTEXITCODE -ne 0) { throw 'No se pudo restaurar el tópico.' }
    $null = Wait-Notification $employee $delayed.id 'TicketCreated'
    Write-Host 'HU-08 smoke OK: eventos, privacidad, lectura, deduplicación y recuperación del outbox.'
} finally {
    if ($brokerStopped) {
        kubectl --context $profile scale deployment/helpdesk-kafka --replicas=1 | Out-Null
    }
    $client.directAccessGrantsEnabled = $originalGrant
    Invoke-RestMethod -Method Put -Uri "$keycloak/admin/realms/helpdesk/clients/$($client.id)" `
        -Headers $management -ContentType 'application/json' -Body ($client | ConvertTo-Json -Depth 30) | Out-Null
}
