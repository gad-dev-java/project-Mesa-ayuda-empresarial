# HU-13: historial auditable local

El detalle `GET /api/v1/tickets/{ticketId}` devuelve historial cronológico. Las entradas de notas internas solo aparecen para ADMIN o el técnico asignado. Los comentarios se auditan sin duplicar su texto en `ticket_history`; repetir una solicitud con la misma clave no añade otra entrada. Los eventos Kafka se consumen en `notification-service`, que no escribe en la base de tickets.

Desde la raíz de este worktree, inicia Docker Desktop y el perfil local:

```powershell
minikube start -p helpdesk-hu01 --driver=docker --memory=7168 --cpus=4 --kubernetes-version=v1.37.0
$env:HELPDESK_DB_PASSWORD = '<clave-local-db>'
$env:HELPDESK_ADMIN_PASSWORD = '<clave-local-admin>'
$env:HELPDESK_DEMO_PASSWORD = '<clave-local-usuarios>'
$env:HELPDESK_DIRECTORY_CLIENT_SECRET = '<secreto-local-directorio>'
.\scripts\start-hu11.ps1
```

Mantén estos reenvíos en dos terminales:

```powershell
kubectl --context helpdesk-hu01 port-forward service/helpdesk-keycloak 8081:8080
kubectl --context helpdesk-hu01 port-forward service/helpdesk-gateway 8080:8080
```

En una tercera terminal, define `HELPDESK_ADMIN_PASSWORD` y `HELPDESK_DEMO_PASSWORD` con los mismos valores y ejecuta:

```powershell
.\scripts\smoke-hu13.ps1
mvn -f .\backend\pom.xml verify
npm ci --prefix .\frontend
npm run test --prefix .\frontend -- --watch=false
npm run build --prefix .\frontend
```

El smoke crea un ticket, comprueba el 404 de un técnico ajeno, asigna, cambia de estado, añade una nota interna y una primera respuesta pública, repite la clave de idempotencia y compara ambas vistas del historial. Restaura el acceso directo temporal del cliente OIDC al terminar. La prueba de integración `NotificationIT` cubre el `eventId` duplicado en Kafka. El cambio real de prioridad pertenece a HU-14; su entrada `PRIORITY_CHANGED` ya se puede leer y mostrar cuando esa historia la escriba. El detector de HU-11 ya aporta incumplimientos SLA.
