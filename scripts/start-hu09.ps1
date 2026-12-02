$ErrorActionPreference = 'Stop'
if (-not $env:HELPDESK_S3_ACCESS_KEY -or -not $env:HELPDESK_S3_SECRET_KEY) {
    throw 'Define HELPDESK_S3_ACCESS_KEY y HELPDESK_S3_SECRET_KEY para HU-09.'
}
& (Join-Path $PSScriptRoot 'start-hu08.ps1')
if ($LASTEXITCODE -ne 0) { throw 'No se pudo preparar HU-09.' }

$profile = 'helpdesk-hu01'
$originalAccess = $env:AWS_ACCESS_KEY_ID
$originalSecret = $env:AWS_SECRET_ACCESS_KEY
$originalRegion = $env:AWS_DEFAULT_REGION
$env:AWS_ACCESS_KEY_ID = $env:HELPDESK_S3_ACCESS_KEY
$env:AWS_SECRET_ACCESS_KEY = $env:HELPDESK_S3_SECRET_KEY
$env:AWS_DEFAULT_REGION = 'us-east-1'
$output = Join-Path $env:TEMP 'hu09-s3-port-forward.out'
$errors = Join-Path $env:TEMP 'hu09-s3-port-forward.err'
$forward = Start-Process -FilePath (Get-Command kubectl).Source `
    -ArgumentList @('--context', $profile, 'port-forward', 'service/helpdesk-seaweedfs', '8333:8333') `
    -WindowStyle Hidden -PassThru -RedirectStandardOutput $output -RedirectStandardError $errors
try {
    $ready = $false
    for ($attempt = 0; $attempt -lt 30; $attempt++) {
        aws --endpoint-url http://localhost:8333 s3api list-buckets *> $null
        if ($LASTEXITCODE -eq 0) { $ready = $true; break }
        Start-Sleep -Seconds 2
    }
    if (-not $ready) { throw 'SeaweedFS S3 no respondió en localhost:8333.' }
    $cors = (Resolve-Path (Join-Path $PSScriptRoot '..\infra\local\s3-cors.json')).Path
    foreach ($bucket in @('helpdesk-originals', 'helpdesk-thumbnails')) {
        aws --endpoint-url http://localhost:8333 s3api head-bucket --bucket $bucket *> $null
        if ($LASTEXITCODE -ne 0) {
            aws --endpoint-url http://localhost:8333 s3api create-bucket --bucket $bucket | Out-Null
            if ($LASTEXITCODE -ne 0) { throw "No se pudo crear $bucket." }
        }
        aws --endpoint-url http://localhost:8333 s3api put-bucket-cors --bucket $bucket `
            --cors-configuration "file://$cors"
        if ($LASTEXITCODE -ne 0) { throw "No se pudo configurar CORS en $bucket." }
    }
    Write-Host 'HU-09 lista: SeaweedFS, buckets y CORS configurados.'
} finally {
    Stop-Process -Id $forward.Id -ErrorAction SilentlyContinue
    $env:AWS_ACCESS_KEY_ID = $originalAccess
    $env:AWS_SECRET_ACCESS_KEY = $originalSecret
    $env:AWS_DEFAULT_REGION = $originalRegion
}
