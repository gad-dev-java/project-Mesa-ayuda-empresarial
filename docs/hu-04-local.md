# HU-04: consultar tickets en Minikube

La consulta usa la base `ticket` existente y Flyway aplica `V3__ticket_query_indexes.sql`.
Comentarios y adjuntos aún no tienen datos; el detalle devuelve listas vacías hasta HU-07 y HU-09.

## Arranque

Desde la raíz, con Docker Desktop activo y las mismas claves si reutilizas el perfil:

```powershell
minikube start -p helpdesk-hu01 --driver=docker --memory=6144 --cpus=4 --kubernetes-version=v1.37.0
$env:HELPDESK_DB_PASSWORD = '<clave-local-db>'
$env:HELPDESK_ADMIN_PASSWORD = '<clave-local-admin>'
$env:HELPDESK_DEMO_PASSWORD = '<clave-local-usuarios>'
$env:HELPDESK_DIRECTORY_CLIENT_SECRET = '<clave-local-directorio>'
.\scripts\start-hu04.ps1
```

Mantén abiertos estos dos port-forward en terminales separadas:

```powershell
kubectl --context helpdesk-hu01 port-forward service/helpdesk-keycloak 8081:8080
```

```powershell
kubectl --context helpdesk-hu01 port-forward service/helpdesk-gateway 8080:8080
```

En una tercera terminal ejecuta `.\scripts\smoke-ticket-core.ps1`. El script crea una categoría,
un ticket y un segundo empleado temporal; prueba lista filtrada, detalle, 404 ajeno y acceso
ADMIN. Borra el usuario temporal y restaura `directAccessGrantsEnabled` del cliente Keycloak.
Las credenciales se leen de variables de entorno y no se imprimen.

Para revisar la interfaz, ejecuta `npm start --prefix .\frontend`, abre
`http://localhost:4200` y entra como `empleado`, `tecnico` o `admin-demo`. Usa `/tickets`
para filtrar y paginar, y abre un ticket para ver historial. El técnico sin asignación
ve una lista vacía; el administrador ve todos.

## Verificación de código

```powershell
.\backend\mvnw.cmd -f .\backend\pom.xml verify
npm run test --prefix .\frontend -- --watch=false
npm run build --prefix .\frontend
```
