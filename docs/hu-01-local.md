# HU-01: prueba local

## Preparación

Usa PowerShell desde la raíz y Docker Desktop en ejecución. El perfil aislado `helpdesk-hu01` requiere unos 6 GiB de memoria disponible. El clúster guarda datos en `emptyDir` para esta demo; al borrar los pods se pierden las cuentas importadas. No reutilices contraseñas reales.

```powershell
minikube start -p helpdesk-hu01 --driver=docker --memory=6144 --cpus=4 --kubernetes-version=v1.37.0
$env:HELPDESK_DB_PASSWORD = '<clave-local-db>'
$env:HELPDESK_ADMIN_PASSWORD = '<clave-local-admin>'
$env:HELPDESK_DEMO_PASSWORD = '<clave-local-usuarios>'
$env:HELPDESK_DIRECTORY_CLIENT_SECRET = '<clave-local-directorio>'
.\scripts\start-hu01.ps1
```

El import de realm solo se ejecuta si no existe `helpdesk`. Para aplicar cambios al JSON de importación en este perfil descartable, actualiza el ConfigMap con `kubectl --context helpdesk-hu01 apply -k .\infra\local`, reinicia `helpdesk-postgres` y espera su rollout; después reinicia `helpdesk-keycloak`. Esto borra las cuentas y sesiones de prueba previas.

## Puertos y frontend

Abre tres terminales y mantén cada proceso activo:

```powershell
kubectl --context helpdesk-hu01 port-forward service/helpdesk-keycloak 8081:8080
```

```powershell
kubectl --context helpdesk-hu01 port-forward service/helpdesk-gateway 8080:8080
```

```powershell
npm ci --prefix .\frontend
npm start --prefix .\frontend
```

Abre `http://localhost:4200` e inicia sesión con `empleado`, `tecnico` o `admin-demo` y la contraseña `HELPDESK_DEMO_PASSWORD`. Cada cuenta ve su sección. `sin-rol` se autentica, pero la consulta `/api/v1/session` devuelve 403. `deshabilitado` no puede iniciar sesión. El token dura cinco minutos; al vencer aparece el aviso y se solicita iniciar sesión de nuevo. Una cuenta deshabilitada durante una sesión puede usar su JWT hasta el vencimiento.

## Comprobaciones rápidas

```powershell
curl.exe -i http://localhost:8080/api/v1/session
.\backend\mvnw.cmd -f .\backend\pom.xml verify
npm test --prefix .\frontend -- --watch=false
```

La primera llamada debe devolver 401 y un `ApiError`. Para comprobar 200 y 403 a través del gateway, observa la petición `/api/v1/session` en las herramientas de red del navegador al iniciar sesión con las cuentas anteriores. Cambiar solo los enlaces en el DOM no altera roles ni autoriza la petición en el backend.
