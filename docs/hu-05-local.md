# HU-05: asignación en Minikube

Usa un perfil nuevo `helpdesk-hu01` o vacía el perfil de prueba anterior antes de arrancar: Keycloak solo importa `keycloak-realm.json` cuando crea el realm. HU-05 añade el cliente confidencial `helpdesk-directory`, el scope opcional `kc-admin-api` requerido por Keycloak 26.8.2 y los permisos `realm-management/view-users` y `view-realm` para consultar miembros del rol `TECNICO`. No uses contraseñas reales.

```powershell
minikube start -p helpdesk-hu01 --driver=docker --memory=6144 --cpus=4 --kubernetes-version=v1.37.0
$env:HELPDESK_DB_PASSWORD = '<clave-local-db>'
$env:HELPDESK_ADMIN_PASSWORD = '<clave-local-admin>'
$env:HELPDESK_DEMO_PASSWORD = '<clave-local-usuarios>'
$env:HELPDESK_DIRECTORY_CLIENT_SECRET = '<secreto-local-directorio>'
.\scripts\start-hu05.ps1
```

Abre dos terminales para los puertos. Mantén ambos procesos abiertos:

```powershell
kubectl --context helpdesk-hu01 port-forward service/helpdesk-keycloak 8081:8080
```

```powershell
kubectl --context helpdesk-hu01 port-forward service/helpdesk-gateway 8080:8080
```

En una tercera terminal, vuelve a definir las mismas contraseñas de prueba y ejecuta:

```powershell
$env:HELPDESK_ADMIN_PASSWORD = '<clave-local-admin>'
$env:HELPDESK_DEMO_PASSWORD = '<clave-local-usuarios>'
$env:HELPDESK_DIRECTORY_CLIENT_SECRET = '<secreto-local-directorio>'
.\scripts\smoke-hu05.ps1
```

El script habilita temporalmente el inicio de sesión directo del cliente de prueba, obtiene tokens, crea una categoría, un ticket y dos técnicos de prueba: uno activo y otro deshabilitado. Después comprueba el filtro de técnicos activos, asignación, reasignación, idempotencia, 409, 422 y 403; finalmente elimina los usuarios temporales y restablece el cliente. Para revisar la interfaz, inicia Angular con `npm start --prefix .\frontend`, abre `http://localhost:4200`, entra como `admin-demo` y abre el ticket creado por el script desde la lista. Debe aparecer el selector administrativo y el historial de asignación.

El contrato exige `Idempotency-Key` (8–128 caracteres) y `expectedVersion` en POST `/api/v1/tickets/{ticketId}/assign`. Repetir exactamente la solicitud y la clave devuelve 200 sin duplicar historial; cambiar su contenido con la misma clave, usar una versión antigua o asignar un ticket `CLOSED` devuelve 409. Un usuario que no es técnico activo devuelve 422, y un no administrador recibe 403. El smoke comprueba que el cliente de directorio lee el rol `TECNICO`; las pruebas de integración cubren además estados cerrados y rollback de datos.

```powershell
mvn -f .\backend\pom.xml verify
npm run test --prefix .\frontend -- --watch=false
npm run build --prefix .\frontend
```

El registro `TicketAssigned` queda en `outbox_event` dentro de la misma transacción que el ticket y el historial. HU-08 conectará el publicador Kafka y la notificación al técnico. El smoke de `docs/implementation-plan.md` para el hito completo requiere HU-06, HU-07 y HU-13; todavía no corresponde ejecutarlo.
