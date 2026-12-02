# HU-11: incumplimientos SLA en Minikube

El detector de `ticket-service` revisa cada 30 segundos los vencimientos guardados en PostgreSQL. La marca, el historial y el evento outbox se confirman en una transacción. `notification-service` entrega la alerta al técnico asignado; el listado `breached=true` muestra los tickets vencidos visibles para ADMIN y TECNICO.

Desde la raíz del repositorio, inicia Docker Desktop y prepara el perfil local en PowerShell:

```powershell
minikube start -p helpdesk-hu01 --driver=docker --memory=7168 --cpus=4 --kubernetes-version=v1.37.0
$env:HELPDESK_DB_PASSWORD = '<clave-local-db>'
$env:HELPDESK_ADMIN_PASSWORD = '<clave-local-admin>'
$env:HELPDESK_DEMO_PASSWORD = '<clave-local-usuarios>'
$env:HELPDESK_DIRECTORY_CLIENT_SECRET = '<secreto-local-directorio>'
.\scripts\start-hu11.ps1
```

Mantén estos reenvíos activos en terminales separadas:

```powershell
kubectl --context helpdesk-hu01 port-forward service/helpdesk-keycloak 8081:8080
kubectl --context helpdesk-hu01 port-forward service/helpdesk-gateway 8080:8080
```

En otra terminal define `HELPDESK_ADMIN_PASSWORD` y `HELPDESK_DEMO_PASSWORD` con los mismos valores y ejecuta:

```powershell
.\scripts\smoke-hu11.ps1
.\backend\mvnw.cmd -f .\backend\pom.xml verify
npm run test --prefix .\frontend -- --watch=false
npm run build --prefix .\frontend
```

El smoke reduce temporalmente la política HIGH a 1 minuto para respuesta y 2 para resolución; crea y asigna un ticket sin responder, espera ambas alertas, comprueba el historial, el listado de ADMIN y TECNICO, las dos notificaciones del técnico y la ausencia de alertas para el solicitante. Espera otra ejecución para detectar duplicados. Al terminar restaura la política y el acceso directo temporal del cliente de prueba de Keycloak. Puede tardar unos cuatro minutos.

Para revisar el panel, abre `http://localhost:4200/admin` o `/tecnico` después de `npm start --prefix .\frontend` y sigue el enlace a tickets vencidos. HU-12 añadirá métricas agregadas y Redis; `smoke-sla-metrics.ps1` del hito 4 no aplica todavía a HU-11 aislada.
