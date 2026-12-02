# HU-09: adjuntos y miniaturas en local

Desde la raíz del repositorio, inicia Docker Desktop y el perfil aislado. Define contraseñas y credenciales **solo locales** en la sesión de PowerShell; usa valores propios, sin guardarlos en Git.

```powershell
minikube start -p helpdesk-hu01 --driver=docker --memory=7168 --cpus=4 --kubernetes-version=v1.37.0
$env:HELPDESK_DB_PASSWORD = '<clave-local-db>'
$env:HELPDESK_ADMIN_PASSWORD = '<clave-local-admin>'
$env:HELPDESK_DEMO_PASSWORD = '<clave-local-usuarios>'
$env:HELPDESK_DIRECTORY_CLIENT_SECRET = '<secreto-local-directorio>'
$env:HELPDESK_S3_ACCESS_KEY = '<clave-local-s3>'
$env:HELPDESK_S3_SECRET_KEY = '<secreto-local-s3>'
.\scripts\start-hu09.ps1
sam build --use-container --template-file .\infra\sam\template.yaml --build-dir .\infra\sam\.aws-sam\build
```

`start-hu09.ps1` ejecuta las migraciones Flyway, carga las imágenes en Minikube, configura SeaweedFS y crea `helpdesk-originals` y `helpdesk-thumbnails` con CORS para Angular en `localhost:4200`. Requiere AWS CLI local para crear los buckets. La Lambda usa SAM y se invoca explícitamente: SeaweedFS no dispara eventos Lambda automáticamente.

Mantén tres reenvíos limitados a `127.0.0.1` en terminales separadas. SAM se conecta al NodePort 30833 dentro de la red privada Docker `helpdesk-hu01`.

```powershell
kubectl --context helpdesk-hu01 port-forward --address 127.0.0.1 service/helpdesk-keycloak 8081:8080
kubectl --context helpdesk-hu01 port-forward --address 127.0.0.1 service/helpdesk-gateway 8080:8080
kubectl --context helpdesk-hu01 port-forward --address 127.0.0.1 service/helpdesk-seaweedfs 8333:8333
```

En otra terminal, define las mismas cuatro variables `HELPDESK_ADMIN_PASSWORD`, `HELPDESK_DEMO_PASSWORD`, `HELPDESK_S3_ACCESS_KEY` y `HELPDESK_S3_SECRET_KEY`, y ejecuta:

```powershell
.\scripts\smoke-attachments-local.ps1
.\backend\mvnw.cmd -f .\backend\pom.xml verify
npm run test --prefix .\frontend -- --watch=false
npm run build --prefix .\frontend
```

El smoke crea un ticket, comprueba límites y permisos, sube una imagen por URL prefirmada, confirma con HEAD, descarga el original e invoca SAM para generar la miniatura. También prueba una imagen corrupta: la función falla sin borrar el original. `env.local.json` y el evento temporal se crean y eliminan durante la prueba; están excluidos de Git. Para revisar Angular, ejecuta `npm start --prefix .\frontend` y abre un ticket en `http://localhost:4200/tickets`.

La prueba de S3/Lambda reales corresponde al hito 7. Si creaste el perfil solo para esta prueba, puedes retirarlo con `minikube delete -p helpdesk-hu01`.
