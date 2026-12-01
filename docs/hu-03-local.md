# HU-03: crear un ticket en Minikube

Reutiliza el perfil descartable `helpdesk-hu01` y las cuentas de `docs/hu-01-local.md`. Si el perfil ya existe, conserva las mismas contraseñas: actualizar el Secret no cambia las cuentas importadas en Keycloak o PostgreSQL. Flyway aplica `V2__create_ticket_core.sql` a la base `ticket` y precarga cuatro políticas SLA. El evento `TicketCreated` queda en outbox; su publicación en Kafka llega con HU-08.

## Levantar el entorno

Desde la raíz, con Docker Desktop activo:

```powershell
minikube start -p helpdesk-hu01 --driver=docker --memory=6144 --cpus=4 --kubernetes-version=v1.37.0
$env:HELPDESK_DB_PASSWORD = '<clave-local-db>'
$env:HELPDESK_ADMIN_PASSWORD = '<clave-local-admin>'
$env:HELPDESK_DEMO_PASSWORD = '<clave-local-usuarios>'
$env:HELPDESK_DIRECTORY_CLIENT_SECRET = '<clave-local-directorio>'
.\scripts\start-hu03.ps1
```

En dos terminales separadas:

```powershell
kubectl --context helpdesk-hu01 port-forward service/helpdesk-keycloak 8081:8080
```

```powershell
kubectl --context helpdesk-hu01 port-forward service/helpdesk-gateway 8080:8080
```

Inicia Angular con `npm start --prefix .\frontend` y abre `http://localhost:4200`. Entra como `admin-demo` y crea una categoría activa `Hardware` en `/admin/categorias`. Cierra sesión, entra como `empleado` y abre `/empleado/nuevo-ticket`. Escribe un título de al menos cinco caracteres y una descripción de al menos diez, elige `Hardware` y una prioridad. La respuesta debe mostrar un identificador, estado `NEW` y los dos vencimientos. Si el envío falla por red, el formulario reutiliza la misma clave al reintentar sin cambios.

## Comprobaciones

```powershell
curl.exe -i http://localhost:8080/api/v1/tickets
.\backend\mvnw.cmd -f .\backend\pom.xml verify
npm run test --prefix .\frontend -- --watch=false
npm run build --prefix .\frontend
```

La llamada sin token debe devolver 401. `TicketCreationIT` comprueba 201, 400, 403, 409, 422 y 503, el solicitante del JWT, el snapshot SLA, reintentos concurrentes, y la reversión de ticket/historial/outbox/idempotencia si falla la escritura del evento. La consulta de tickets se prueba en `docs/hu-04-local.md`; la publicación del outbox se prueba en `docs/hu-08-local.md`.
