# HU-10: administrar políticas SLA en Minikube

HU-03 ya creó `sla_policy` mediante Flyway V2, precargó LOW, MEDIUM, HIGH y CRITICAL y guarda los plazos como snapshot al crear cada ticket. HU-10 añade GET/PUT de administración; no necesita otra migración ni servicios cloud.

Desde la raíz del repositorio, inicia Docker Desktop y el perfil local. Define credenciales de prueba propias en la sesión de PowerShell:

```powershell
minikube start -p helpdesk-hu01 --driver=docker --memory=7168 --cpus=4 --kubernetes-version=v1.37.0
$env:HELPDESK_DB_PASSWORD = '<clave-local-db>'
$env:HELPDESK_ADMIN_PASSWORD = '<clave-local-admin>'
$env:HELPDESK_DEMO_PASSWORD = '<clave-local-usuarios>'
$env:HELPDESK_DIRECTORY_CLIENT_SECRET = '<secreto-local-directorio>'
.\scripts\start-hu08.ps1
```

Mantén estos reenvíos, cada uno en su propia terminal:

```powershell
kubectl --context helpdesk-hu01 port-forward --address 127.0.0.1 service/helpdesk-keycloak 8081:8080
kubectl --context helpdesk-hu01 port-forward --address 127.0.0.1 service/helpdesk-gateway 8080:8080
```

En una tercera terminal, vuelve a definir `HELPDESK_ADMIN_PASSWORD` y `HELPDESK_DEMO_PASSWORD` con los mismos valores y ejecuta:

```powershell
.\scripts\smoke-hu10.ps1
.\backend\mvnw.cmd -f .\backend\pom.xml verify
npm run test --prefix .\frontend -- --watch=false
npm run build --prefix .\frontend
```

El smoke habilita temporalmente el acceso directo del cliente de prueba en Keycloak, obtiene tokens de administrador y empleado y comprueba permisos, validaciones y las cuatro políticas iniciales. Crea un ticket antes y otro después de editar HIGH; verifica que el primero conserva sus vencimientos y el segundo usa los nuevos plazos. Al terminar restaura la política HIGH y la configuración de Keycloak.

Para revisar la interfaz, ejecuta `npm start --prefix .\frontend`, abre `http://localhost:4200/admin/sla` como administrador y consulta el estado de los plazos en el detalle de un ticket. El estado visual se deriva de los vencimientos y las fechas reales de respuesta/resolución. Las alertas periódicas y las métricas pertenecen a HU-11 y HU-12; por eso `smoke-sla-metrics.ps1` del hito 4 aún no aplica a HU-10 aislada.

Si creaste el perfil exclusivamente para esta prueba, retíralo con `minikube delete -p helpdesk-hu01`.
