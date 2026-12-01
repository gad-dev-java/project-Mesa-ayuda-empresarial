# HU-08: notificaciones internas en Minikube

HU-08 integra el outbox de `ticket-service` con Kafka y la bandeja de `notification-service`. Usa un perfil local aislado. Desde la raíz en PowerShell, con Docker Desktop disponible:

```powershell
minikube start -p helpdesk-hu01 --driver=docker --memory=7168 --cpus=4 --kubernetes-version=v1.37.0
$env:HELPDESK_DB_PASSWORD = '<clave-local-db>'
$env:HELPDESK_ADMIN_PASSWORD = '<clave-local-admin>'
$env:HELPDESK_DEMO_PASSWORD = '<clave-local-usuarios>'
$env:HELPDESK_DIRECTORY_CLIENT_SECRET = '<secreto-local-directorio>'
.\scripts\start-hu08.ps1
```

En terminales separadas, deja activos los reenvíos:

```powershell
kubectl --context helpdesk-hu01 port-forward service/helpdesk-keycloak 8081:8080
kubectl --context helpdesk-hu01 port-forward service/helpdesk-gateway 8080:8080
```

En otra terminal, vuelve a definir `HELPDESK_ADMIN_PASSWORD` y `HELPDESK_DEMO_PASSWORD` con los mismos valores y ejecuta:

```powershell
.\scripts\smoke-hu08.ps1
.\backend\mvnw.cmd -f .\backend\pom.xml verify
npm run test --prefix .\frontend -- --watch=false
npm run build --prefix .\frontend
```

El smoke crea, asigna, comenta y resuelve un ticket. Verifica destinatarios, cola de administrador, nota interna privada, lectura individual y rechazo de una notificación ajena. Reenvía el mismo evento Kafka para comprobar deduplicación. Detiene temporalmente el broker, crea otro ticket y comprueba que el outbox queda pendiente; luego restaura Kafka y espera la notificación. El cliente de prueba de Keycloak habilita temporalmente el acceso directo y restaura su configuración al terminar. Kafka usa almacenamiento efímero local: el smoke recrea el tópico tras reiniciar el broker.

La vista Angular se revisa con `npm start --prefix .\frontend` y `http://localhost:4200/notifications`. El evento `TicketSlaBreached` puede consumirse, pero HU-11 aún debe producirlo y mostrar los vencimientos en el tablero. Si el perfil se creó exclusivamente para esta prueba, elimínalo al finalizar con `minikube delete -p helpdesk-hu01`.
