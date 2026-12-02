$ErrorActionPreference = 'Stop'
$repo = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$secretFile = Join-Path $repo 'infra/local/hu09-secrets.local.env'
if (Test-Path $secretFile) {
    $localSecrets = Get-Content $secretFile -Raw | ConvertFrom-Json
    foreach ($name in @('HELPDESK_ADMIN_PASSWORD', 'HELPDESK_DEMO_PASSWORD', 'HELPDESK_S3_ACCESS_KEY', 'HELPDESK_S3_SECRET_KEY')) {
        if (-not [Environment]::GetEnvironmentVariable($name)) {
            [Environment]::SetEnvironmentVariable($name, $localSecrets.$name, 'Process')
        }
    }
}
foreach ($name in @('HELPDESK_ADMIN_PASSWORD', 'HELPDESK_DEMO_PASSWORD', 'HELPDESK_S3_ACCESS_KEY', 'HELPDESK_S3_SECRET_KEY')) {
    if (-not [Environment]::GetEnvironmentVariable($name)) { throw "Define $name." }
}

$keycloak = 'http://localhost:8081'
$gateway = 'http://localhost:8080'
$s3 = 'http://localhost:8333'
$work = Join-Path $repo 'infra/sam/.aws-sam/smoke'
New-Item -ItemType Directory -Force -Path $work | Out-Null
$png = Join-Path $work 'sample.png'
$jpeg = Join-Path $work 'sample.jpg'
$bad = Join-Path $work 'corrupt.jpg'
$eventFile = Join-Path $repo 'infra/sam/events/s3-object-created.json'
$envFile = Join-Path $repo 'infra/sam/env.local.json'

function Token([string]$username) {
    $result = Invoke-RestMethod -Method Post -Uri "$keycloak/realms/helpdesk/protocol/openid-connect/token" `
        -ContentType 'application/x-www-form-urlencoded' `
        -Body @{ client_id = 'helpdesk-spa'; grant_type = 'password'; username = $username; password = $env:HELPDESK_DEMO_PASSWORD }
    return $result.access_token
}
function Status([string]$method, [string]$uri, [hashtable]$headers, $body) {
    try {
        $parameters = @{ Method = $method; Uri = $uri; Headers = $headers }
        if ($null -ne $body) {
            $parameters.Body = ($body | ConvertTo-Json -Depth 8)
            $parameters.ContentType = 'application/json'
        }
        return [int](Invoke-WebRequest @parameters).StatusCode
    } catch {
        if (-not $_.Exception.Response) { throw }
        return [int]$_.Exception.Response.StatusCode
    }
}
function Presign([string]$ticketId, [string]$token, [string]$name, [string]$type, [long]$size) {
    return Invoke-RestMethod -Method Post -Uri "$gateway/api/v1/tickets/$ticketId/attachments/presign" `
        -Headers @{ Authorization = "Bearer $token" } -ContentType 'application/json' `
        -Body (@{ fileName = $name; contentType = $type; sizeBytes = $size } | ConvertTo-Json)
}
function Upload($signed, [byte[]]$bytes) {
    $headers = @{}
    foreach ($property in $signed.uploadHeaders.PSObject.Properties) { $headers[$property.Name] = $property.Value }
    Invoke-WebRequest -Method Put -Uri $signed.uploadUrl -Headers $headers -Body $bytes | Out-Null
}
function Complete([string]$ticketId, [string]$attachmentId, [string]$token) {
    return Invoke-RestMethod -Method Post `
        -Uri "$gateway/api/v1/tickets/$ticketId/attachments/$attachmentId/complete" `
        -Headers @{ Authorization = "Bearer $token" }
}
function Invoke-Thumbnail([string]$ticketId, [string]$attachmentId, [string]$size) {
    $event = Get-Content (Join-Path $repo 'infra/sam/events/s3-object-created.example.json') -Raw | ConvertFrom-Json
    $event.Records[0].s3.object.key = "$ticketId/$attachmentId"
    $event.Records[0].s3.object.size = [int]$size
    $event | ConvertTo-Json -Depth 20 | Set-Content -LiteralPath $eventFile
    $sam = Get-Command sam -ErrorAction SilentlyContinue
    $samPath = if ($sam) { $sam.Source } else { 'C:\Program Files\Amazon\AWSSAMCLI\bin\sam.cmd' }
    if (-not (Test-Path $samPath)) { throw 'AWS SAM CLI no está instalado.' }
    $env:SAM_CLI_TELEMETRY = '0'
    $env:APPDATA = Join-Path $repo 'infra/sam/.aws-sam/appdata'
    & $samPath local invoke ThumbnailFunction --docker-network helpdesk-hu01 `
        --template-file (Join-Path $repo 'infra/sam/.aws-sam/build/template.yaml') `
        --event $eventFile --env-vars $envFile
}

$master = Invoke-RestMethod -Method Post -Uri "$keycloak/realms/master/protocol/openid-connect/token" `
    -ContentType 'application/x-www-form-urlencoded' `
    -Body @{ client_id = 'admin-cli'; grant_type = 'password'; username = 'local-admin'; password = $env:HELPDESK_ADMIN_PASSWORD }
$management = @{ Authorization = "Bearer $($master.access_token)" }
$client = (Invoke-RestMethod -Uri "$keycloak/admin/realms/helpdesk/clients?clientId=helpdesk-spa" `
    -Headers $management)[0]
if (-not $client) { throw 'Cliente helpdesk-spa no encontrado.' }
$originalGrant = $client.directAccessGrantsEnabled
try {
    $client.directAccessGrantsEnabled = $true
    Invoke-RestMethod -Method Put -Uri "$keycloak/admin/realms/helpdesk/clients/$($client.id)" `
        -Headers $management -ContentType 'application/json' -Body ($client | ConvertTo-Json -Depth 30) | Out-Null
    $admin = Token 'admin-demo'
    $employee = Token 'empleado'
    $outsider = Token 'tecnico'
    $suffix = [guid]::NewGuid().ToString('N').Substring(0, 8)
    $category = Invoke-RestMethod -Method Post -Uri "$gateway/api/v1/categories" `
        -Headers @{ Authorization = "Bearer $admin" } -ContentType 'application/json' `
        -Body (@{ name = "HU09-$suffix" } | ConvertTo-Json)
    $ticket = Invoke-RestMethod -Method Post -Uri "$gateway/api/v1/tickets" `
        -Headers @{ Authorization = "Bearer $employee"; 'Idempotency-Key' = [guid]::NewGuid().ToString() } `
        -ContentType 'application/json' `
        -Body (@{ title = "Adjuntos HU09 $suffix"; description = 'Prueba local de adjuntos';
                categoryId = $category.id; priority = 'HIGH' } | ConvertTo-Json)
    $id = $ticket.id
    $base = "$gateway/api/v1/tickets/$id/attachments"
    $employeeHeaders = @{ Authorization = "Bearer $employee" }
    $outsiderHeaders = @{ Authorization = "Bearer $outsider" }

    if ((Status 'Post' "$base/presign" $employeeHeaders @{ fileName = 'bad.txt'; contentType = 'text/plain'; sizeBytes = 2 }) -ne 422) { throw 'Tipo no permitido.' }
    if ((Status 'Post' "$base/presign" $employeeHeaders @{ fileName = 'large.pdf'; contentType = 'application/pdf'; sizeBytes = 10485761 }) -ne 422) { throw 'Tamaño mayor de 10 MiB.' }
    if ((Status 'Post' "$base/presign" $outsiderHeaders @{ fileName = 'x.pdf'; contentType = 'application/pdf'; sizeBytes = 5 }) -ne 404) { throw 'Usuario ajeno pudo reservar un adjunto.' }

    Push-Location $repo
    try {
        node -e 'const fs=require("fs");const {Jimp}=require("./lambda/thumbnail/node_modules/jimp");(async()=>{const image=new Jimp({width:8,height:8,color:0xff0000ff});fs.writeFileSync(process.argv[1],await image.getBuffer("image/png"));fs.writeFileSync(process.argv[2],await image.getBuffer("image/jpeg"))})()' $png $jpeg
        if ($LASTEXITCODE -ne 0) { throw 'No se pudieron generar imágenes locales.' }
    } finally { Pop-Location }
    $pngBytes = [IO.File]::ReadAllBytes($png)
    $signed = Presign $id $employee 'sample.png' 'image/png' $pngBytes.Length
    if ((Status 'Post' "$base/$($signed.attachmentId)/complete" $employeeHeaders $null) -ne 409) { throw 'Carga incompleta no devolvió 409.' }
    $before = Invoke-RestMethod -Uri "$gateway/api/v1/tickets/$id" -Headers $employeeHeaders
    if ($before.attachments.Count -ne 0) { throw 'Carga incompleta apareció en el detalle.' }
    Upload $signed $pngBytes
    $ready = Complete $id $signed.attachmentId $employee
    if ($ready.state -ne 'READY' -or (Complete $id $signed.attachmentId $employee).id -ne $ready.id) { throw 'Confirmación no dejó READY/idempotente.' }
    if ((Status 'Get' "$base/$($ready.id)/download-url" $outsiderHeaders $null) -ne 404) { throw 'Usuario ajeno pudo descargar.' }
    $download = Invoke-RestMethod -Uri "$base/$($ready.id)/download-url" -Headers $employeeHeaders
    $downloadPath = Join-Path $work 'downloaded.png'
    Invoke-WebRequest -Uri $download.downloadUrl -OutFile $downloadPath
    if ([IO.File]::ReadAllBytes($downloadPath).Length -ne $pngBytes.Length) { throw 'Descarga incompleta.' }

    $jpegBytes = [IO.File]::ReadAllBytes($jpeg)
    $jpegSigned = Presign $id $employee 'sample.jpg' 'image/jpeg' $jpegBytes.Length
    Upload $jpegSigned $jpegBytes
    $jpegReady = Complete $id $jpegSigned.attachmentId $employee

    [IO.File]::WriteAllBytes($bad, [byte[]](0xff, 0xd8, 0xff, 0x00, 0x01, 0x02, 0x03, 0x04))
    $badBytes = [IO.File]::ReadAllBytes($bad)
    $corrupt = Presign $id $employee 'corrupt.jpg' 'image/jpeg' $badBytes.Length
    Upload $corrupt $badBytes
    Complete $id $corrupt.attachmentId $employee | Out-Null
    for ($i = 0; $i -lt 2; $i++) { Presign $id $employee "pending-$i.pdf" 'application/pdf' 5 | Out-Null }
    if ((Status 'Post' "$base/presign" $employeeHeaders @{ fileName = 'sixth.pdf'; contentType = 'application/pdf'; sizeBytes = 5 }) -ne 422) { throw 'Sexto adjunto no devolvió 422.' }

    $env:AWS_ACCESS_KEY_ID = $env:HELPDESK_S3_ACCESS_KEY
    $env:AWS_SECRET_ACCESS_KEY = $env:HELPDESK_S3_SECRET_KEY
    $env:AWS_DEFAULT_REGION = 'us-east-1'
    $minikubeIp = minikube ip -p helpdesk-hu01
    if ($LASTEXITCODE -ne 0) { throw 'No se pudo obtener IP de Minikube.' }
    @{ ThumbnailFunction = @{ ORIGINALS_BUCKET = 'helpdesk-originals'; THUMBNAILS_BUCKET = 'helpdesk-thumbnails';
            S3_ENDPOINT = "http://${minikubeIp}:30833"; S3_ACCESS_KEY = $env:HELPDESK_S3_ACCESS_KEY;
            S3_SECRET_KEY = $env:HELPDESK_S3_SECRET_KEY } } | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath $envFile
    Invoke-Thumbnail $id $ready.id $pngBytes.Length
    if ($LASTEXITCODE -ne 0) { throw 'SAM no pudo generar la miniatura.' }
    aws --endpoint-url $s3 s3api head-object --bucket helpdesk-thumbnails --key "$id/$($ready.id)" | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'No se creó la miniatura.' }
    Invoke-Thumbnail $id $jpegReady.id $jpegBytes.Length
    if ($LASTEXITCODE -ne 0) { throw 'SAM no pudo generar la miniatura JPEG.' }
    aws --endpoint-url $s3 s3api head-object --bucket helpdesk-thumbnails --key "$id/$($jpegReady.id)" | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'No se creó la miniatura JPEG.' }
    $detail = Invoke-RestMethod -Uri "$gateway/api/v1/tickets/$id" -Headers $employeeHeaders
    if ($detail.attachments.Count -ne 3 -or
            -not ($detail.attachments | Where-Object id -eq $ready.id).thumbnailAvailable -or
            -not ($detail.attachments | Where-Object id -eq $jpegReady.id).thumbnailAvailable) {
        throw 'Miniaturas no visibles en el detalle.'
    }
    Invoke-Thumbnail $id $corrupt.attachmentId $badBytes.Length | Out-Null
    aws --endpoint-url $s3 s3api head-object --bucket helpdesk-originals --key "$id/$($corrupt.attachmentId)" | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'Error de miniatura eliminó el original.' }
    Write-Host 'HU-09 smoke OK: límites, carga, HEAD, autorización, miniaturas PNG/JPEG y conservación del original.'
} finally {
    $master = Invoke-RestMethod -Method Post -Uri "$keycloak/realms/master/protocol/openid-connect/token" `
        -ContentType 'application/x-www-form-urlencoded' `
        -Body @{ client_id = 'admin-cli'; grant_type = 'password'; username = 'local-admin'; password = $env:HELPDESK_ADMIN_PASSWORD }
    $management = @{ Authorization = "Bearer $($master.access_token)" }
    $client.directAccessGrantsEnabled = $originalGrant
    Invoke-RestMethod -Method Put -Uri "$keycloak/admin/realms/helpdesk/clients/$($client.id)" `
        -Headers $management -ContentType 'application/json' -Body ($client | ConvertTo-Json -Depth 30) | Out-Null
    Remove-Item -LiteralPath $envFile -ErrorAction SilentlyContinue
    Remove-Item -LiteralPath $eventFile -ErrorAction SilentlyContinue
}
