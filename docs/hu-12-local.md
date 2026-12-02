# HU-12: métricas del servicio en Minikube

`GET /api/v1/metrics/overview?from=AAAA-MM-DD&to=AAAA-MM-DD` devuelve métricas de tickets creados en el rango inclusivo de fechas UTC. Solo ADMIN puede consultarlo. PostgreSQL es la fuente de verdad; Redis guarda respuestas durante 60 segundos. La revisión de métricas cambia al crear tickets o modificar estado, prioridad, resolución o banderas SLA. Si Redis falla, la consulta usa PostgreSQL.

Desde la raíz, inicia Docker Desktop y el perfil local en PowerShell:

```powershell
minikube start -p helpdesk-hu01 --driver=docker --memory=7168 --cpus=4 --kubernetes-version=v1.37.0
$env:HELPDESK_DB_PASSWORD = '<clave-local-db>'
$env:HELPDESK_ADMIN_PASSWORD = '<clave-local-admin>'
$env:HELPDESK_DEMO_PASSWORD = '<clave-local-usuarios>'
$env:HELPDESK_DIRECTORY_CLIENT_SECRET = '<secreto-local-directorio>'
.\scripts\start-hu12.ps1
```

Mantén estos reenvíos en terminales separadas:

```powershell
kubectl --context helpdesk-hu01 port-forward service/helpdesk-keycloak 8081:8080
kubectl --context helpdesk-hu01 port-forward service/helpdesk-gateway 8080:8080
```

En una tercera terminal define de nuevo `HELPDESK_ADMIN_PASSWORD` y `HELPDESK_DEMO_PASSWORD` y ejecuta:

```powershell
.\scripts\smoke-sla-metrics.ps1
.\backend\mvnw.cmd -f .\backend\pom.xml verify
npm run test --prefix .\frontend -- --watch=false
npm run build --prefix .\frontend
```

El smoke crea un ticket con plazos SLA temporales de 1 y 2 minutos, compara el tablero antes y después de crear, vencer y resolver, comprueba una lectura desde caché y detiene Redis temporalmente para verificar la consulta directa a PostgreSQL. Restaura Redis, la política HIGH y la configuración de Keycloak. Puede tardar unos cuatro minutos. La vista ADMIN está en `http://localhost:4200/admin/metrics` después de `npm start --prefix .\frontend`.

HU-14 añadirá el endpoint para cambiar prioridad. La migración V8 ya invalida la caché cuando cambia `ticket.priority`; la prueba de integración de HU-12 lo comprueba mediante una escritura de prueba en PostgreSQL, sin implementar HU-14.
