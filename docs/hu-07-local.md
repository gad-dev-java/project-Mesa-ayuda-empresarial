# HU-07: conversación y notas internas en Minikube

HU-07 requiere HU-05 integrado. Desde la raíz en PowerShell, con Docker Desktop disponible, crea un perfil aislado y usa secretos locales de prueba:

```powershell
minikube start -p helpdesk-hu01 --driver=docker --memory=6144 --cpus=4 --kubernetes-version=v1.37.0
$env:HELPDESK_DB_PASSWORD = '<clave-local-db>'
$env:HELPDESK_ADMIN_PASSWORD = '<clave-local-admin>'
$env:HELPDESK_DEMO_PASSWORD = '<clave-local-usuarios>'
$env:HELPDESK_DIRECTORY_CLIENT_SECRET = '<secreto-local-directorio>'
.\scripts\start-hu07.ps1
```

En dos terminales separadas, deja activos los reenvíos:

```powershell
kubectl --context helpdesk-hu01 port-forward service/helpdesk-keycloak 8081:8080
kubectl --context helpdesk-hu01 port-forward service/helpdesk-gateway 8080:8080
```

En otra terminal define `HELPDESK_ADMIN_PASSWORD` y `HELPDESK_DEMO_PASSWORD` con los mismos valores y ejecuta:

```powershell
.\scripts\smoke-hu07.ps1
.\backend\mvnw.cmd -f .\backend\pom.xml verify
npm run test --prefix .\frontend -- --watch=false
npm run build --prefix .\frontend
```

El smoke crea un ticket, lo asigna y comprueba comentario público, nota interna, primera respuesta, idempotencia y errores 400/403. El cliente de pruebas de Keycloak habilita temporalmente el acceso directo y restaura su configuración al terminar. Para revisar la interfaz, ejecuta `npm start --prefix .\frontend` y abre `http://localhost:4200`.

Flyway aplica `V5__ticket_comments.sql`; el evento `PublicCommentAdded` se guarda en outbox y HU-08 publica ese evento en Kafka. Consulta `docs/hu-08-local.md` para probar la entrega. El smoke completo del Hito 2 aún requiere HU-13/HU-14. Al terminar, si este perfil era exclusivo para esta prueba: `minikube delete -p helpdesk-hu01`.
