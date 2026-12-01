$ErrorActionPreference = 'Stop'
& (Join-Path $PSScriptRoot 'start-hu07.ps1')
if ($LASTEXITCODE -ne 0) { throw 'No se pudo preparar HU-08.' }

$profile = 'helpdesk-hu01'
kubectl --context $profile rollout status deployment/helpdesk-kafka --timeout=300s
if ($LASTEXITCODE -ne 0) { throw 'Kafka no quedó listo.' }
kubectl --context $profile exec deployment/helpdesk-kafka -- /opt/kafka/bin/kafka-topics.sh `
    --bootstrap-server localhost:9092 --create --if-not-exists `
    --topic ticket.events.v1 --partitions 1 --replication-factor 1
if ($LASTEXITCODE -ne 0) { throw 'No se pudo crear el tópico ticket.events.v1.' }
Write-Host 'HU-08 lista. Consulta docs/hu-08-local.md para probar la bandeja y Kafka.'
