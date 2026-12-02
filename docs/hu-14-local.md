# HU-14: cambio de prioridad en Minikube

`PATCH /api/v1/tickets/{ticketId}/priority` exige ADMIN, motivo, `expectedVersion` e `Idempotency-Key`. Un cambio actualiza prioridad, versión, historial y la revisión de métricas en una transacción. Los vencimientos SLA guardados al crear el ticket permanecen iguales. Una prioridad igual devuelve el detalle sin escritura. El endpoint no emite un evento Kafka nuevo ni necesita migración Flyway.

Desde la raíz, inicia Docker Desktop y el entorno local en PowerShell:

```powershell
minikube start -p helpdesk-hu01 --driver=docker --memory=7168 --cpus=4 --kubernetes-version=v1.37.0
$env:HELPDESK_DB_PASSWORD = '<clave-local-db>'
$env:HELPDESK_ADMIN_PASSWORD = '<clave-local-admin>'
$env:HELPDESK_DEMO_PASSWORD = '<clave-local-usuarios>'
$env:HELPDESK_DIRECTORY_CLIENT_SECRET = '<secreto-local-directorio>'
.\scripts\start-hu12.ps1
```

Mantén estos reenvíos en dos terminales:

```powershell
kubectl --context helpdesk-hu01 port-forward service/helpdesk-keycloak 8081:8080
kubectl --context helpdesk-hu01 port-forward service/helpdesk-gateway 8080:8080
```

En una tercera terminal, define `HELPDESK_ADMIN_PASSWORD` y `HELPDESK_DEMO_PASSWORD` con los mismos valores y ejecuta:

```powershell
.\scripts\smoke-hu14.ps1
.\backend\mvnw.cmd -f .\backend\pom.xml verify
npm run test --prefix .\frontend -- --watch=false
npm run build --prefix .\frontend
```

El smoke crea un ticket MEDIUM, cambia su prioridad a HIGH y comprueba historial, versión, plazos originales y métricas después de una lectura cacheada. También prueba reintento, prioridad igual, 400, 403 y versión obsoleta 409. Restaura el acceso directo temporal del cliente Keycloak. `TicketPriorityIT` cubre adicionalmente ticket cerrado, 404 y rollback de la transacción. La pantalla de detalle permite al administrador efectuar el cambio.
