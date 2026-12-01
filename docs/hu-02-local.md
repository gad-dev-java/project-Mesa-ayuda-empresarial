# HU-02: categorías en Minikube

HU-02 reutiliza el perfil descartable `helpdesk-hu01` y las cuentas de `docs/hu-01-local.md`. Si ya usaste ese perfil, conserva las mismas tres contraseñas: cambiar el Secret no cambia las credenciales ya importadas en PostgreSQL y Keycloak. Para usar contraseñas nuevas, inicia un perfil descartable desde cero. La base `ticket` es independiente de la base `keycloak` en la misma instancia PostgreSQL. El init container de `helpdesk-ticket` la crea si falta; Flyway aplica `V1__create_category.sql` al arrancar el servicio. No guarda contraseñas en el repositorio.

## Preparación

Desde la raíz del repositorio, con Docker Desktop activo:

```powershell
minikube start -p helpdesk-hu01 --driver=docker --memory=6144 --cpus=4 --kubernetes-version=v1.37.0
$env:HELPDESK_DB_PASSWORD = '<clave-local-db>'
$env:HELPDESK_ADMIN_PASSWORD = '<clave-local-admin>'
$env:HELPDESK_DEMO_PASSWORD = '<clave-local-usuarios>'
$env:HELPDESK_DIRECTORY_CLIENT_SECRET = '<clave-local-directorio>'
.\scripts\start-hu02.ps1
```

Abre terminales separadas para los `port-forward`:

```powershell
kubectl --context helpdesk-hu01 port-forward service/helpdesk-keycloak 8081:8080
```

```powershell
kubectl --context helpdesk-hu01 port-forward service/helpdesk-gateway 8080:8080
```

Arranca el cliente local con `npm start --prefix .\frontend` y abre `http://localhost:4200`. Entra como `admin-demo` y crea `Hardware`; repite `hardware` para comprobar el 409. Desactiva la categoría: debe seguir en la lista administrativa como inactiva. Entra como `empleado`: el selector de categorías activas debe estar vacío. Reactiva `Hardware` como administrador y comprueba que vuelve a aparecer. Un empleado no puede acceder a la ruta de administración ni modificar categorías en la API.

## Comprobaciones

```powershell
curl.exe -i http://localhost:8080/api/v1/categories
.\backend\mvnw.cmd -f .\backend\pom.xml verify
npm run test --prefix .\frontend -- --watch=false
npm run build --prefix .\frontend
```

La llamada sin token debe devolver 401. Las pruebas de integración con Testcontainers comprueban 201, 400, 403, 404, 409, el filtro de activas y que desactivar no borra la fila. El historial de tickets y la conservación de referencias a categorías usadas se comprobarán cuando HU-03/HU-04 creen tickets.
