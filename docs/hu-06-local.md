# HU-06: ciclo de atención en Minikube

HU-06 requiere HU-05 integrado. Usa PowerShell en la raíz, Docker Desktop y un perfil local nuevo `helpdesk-hu01`; el realm de Keycloak se importa solo al crearlo. Usa claves exclusivas de prueba.

```powershell
minikube start -p helpdesk-hu01 --driver=docker --memory=6144 --cpus=4 --kubernetes-version=v1.37.0
$env:HELPDESK_DB_PASSWORD = '<clave-local-db>'
$env:HELPDESK_ADMIN_PASSWORD = '<clave-local-admin>'
$env:HELPDESK_DEMO_PASSWORD = '<clave-local-usuarios>'
$env:HELPDESK_DIRECTORY_CLIENT_SECRET = '<secreto-local-directorio>'
.\scripts\start-hu06.ps1
```

Mantén abiertos estos port-forward en terminales distintas:

```powershell
kubectl --context helpdesk-hu01 port-forward service/helpdesk-keycloak 8081:8080
```

```powershell
kubectl --context helpdesk-hu01 port-forward service/helpdesk-gateway 8080:8080
```

En otra terminal define las mismas claves `HELPDESK_ADMIN_PASSWORD` y `HELPDESK_DEMO_PASSWORD`, y ejecuta `.\scripts\smoke-hu06.ps1`. El script habilita temporalmente el acceso directo del cliente de prueba y lo restaura al salir. Crea tickets y prueba técnico asignado, administrador y solicitante; verifica 403/409, motivo en historial, fechas de resolución e idempotencia. Los datos de prueba creados permanecen en el perfil local para revisión. Para ver los controles de estado, ejecuta `npm start --prefix .\frontend` y abre `http://localhost:4200`.

```powershell
.\backend\mvnw.cmd -f .\backend\pom.xml verify
npm run test --prefix .\frontend -- --watch=false
npm run build --prefix .\frontend
```

Flyway aplica `V4__ticket_history_reason.sql` sin modificar migraciones anteriores. El evento `TicketStatusChanged` queda en `outbox_event`; HU-08 hará la publicación Kafka y las notificaciones. El smoke del Hito 2 en `docs/implementation-plan.md` exige HU-07 y HU-13, por lo que todavía no corresponde ejecutarlo completo.
