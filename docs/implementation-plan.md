# Plan de implementación: mesa de ayuda empresarial 1.0

Estado: propuesta para revisión. Este documento describe trabajo futuro; los comandos se ejecutarán cuando los archivos indicados existan. No se crea código ni dependencias antes de aprobar `docs/`.

## Alcance y regla de avance

La versión 1.0 incluye todas las HU-01 a HU-14 de [`user-stories.md`](user-stories.md). Los hitos son incrementales para poder demostrar y probar cada capacidad; ninguno se considera una versión final recortada. Un hito puede entregar una parte verificable de una HU, pero la HU solo se marca completa cuando cumple todos sus checkboxes. En GitFlow cada HU tiene una rama `feature/HU-XX-descripcion` desde `develop`; el usuario integra allí los incrementos verificados y reserva `main` para versiones estables. El agente no hace staging, commit, push ni merge: entrega el mensaje y los comandos de commit al usuario.

El equipo de desarrollo necesita las versiones indicadas en [`versions.md`](versions.md), Docker, kubectl, AWS SAM CLI y Git. Los comandos siguientes están escritos para PowerShell en Windows y se ejecutan desde la raíz del repositorio. Al crear los proyectos se copiarán las versiones fijadas a Maven Wrapper, `package.json`, `package-lock.json`, imágenes de contenedor y CI.

## Hito 0 — Aprobación y validación de contratos

**Entregable:** arquitectura, historias, OpenAPI, esquema de eventos y guías temáticas enlazadas desde `AGENTS.md` revisados. Se cierran nombres de paquetes, versiones compatibles y formato de errores antes de generar proyectos.

**Verificación documental:**

```powershell
Test-Path .\docs\architecture.md, .\docs\versions.md, .\docs\user-stories.md, .\docs\contracts\openapi.yaml, .\docs\contracts\events\ticket-event.v1.schema.json
Get-Content .\docs\contracts\events\ticket-event.v1.schema.json -Raw | ConvertFrom-Json | Out-Null
npx --yes @redocly/cli lint .\docs\contracts\openapi.yaml
```

**Gate:** revisión del usuario aprobada. Hasta entonces no se crean `src/`, `pom.xml`, `package.json`, Dockerfiles ni manifiestos de implementación.

**Base Git:** si aún no existe repositorio, se puede iniciar con `main`, pero Git necesita un primer commit para materializar también `develop` y las ramas `feature/*`. El agente no crea ese commit: entrega al usuario los comandos para ejecutarlo. Después verifica `main`/`develop` y crea solo la rama de la HU solicitada desde `develop`, sin commit ni push.

## Hito 1 — Base local, identidad y primer ticket

**Historias:** HU-01, HU-02, HU-03, HU-04. **Entregable:** estructura Maven y Angular, Keycloak con roles de prueba, gateway, `ticket-service`, migraciones Flyway, PostgreSQL y vista de creación/listado/detalle. Clave de idempotencia persistida para creación; políticas SLA iniciales para las cuatro prioridades. Se configura y prueba la generación de MapStruct junto con Lombok en una compilación limpia.

La base de HU-10 (tabla `SLA_POLICY` y políticas precargadas) precede a HU-03; la administración de políticas se completa en el Hito 4. El detalle de HU-04 incorpora comentarios, adjuntos e historial en sus hitos respectivos.

**Verificación prevista:**

```powershell
.\backend\mvnw.cmd -f .\backend\pom.xml test
npm ci --prefix .\frontend
npm run test --prefix .\frontend -- --watch=false
minikube start --driver=docker
kubectl apply -k .\infra\k8s\overlays\local
kubectl rollout status deployment/ticket-service -n helpdesk --timeout=180s
.\scripts\smoke-ticket-core.ps1
```

`smoke-ticket-core.ps1` se entregará en este hito: inicia sesión con las cuentas de prueba, crea un ticket, comprueba 201 y verifica que otro empleado recibe 404 al pedirlo.

## Hito 2 — Flujo de atención e historial

**Historias:** HU-05, HU-06, HU-07, HU-13, HU-14. **Entregable:** asignación, transiciones válidas, comentarios públicos, notas internas, cambio justificado de prioridad y historial. Pruebas de concurrencia optimista y permisos.

HU-13 muestra aquí los tipos de historial disponibles; agrega incumplimientos SLA cuando HU-11 se entregue en el Hito 4. HU-05, HU-06 y HU-07 guardan eventos en outbox; su publicación y las notificaciones se completan con HU-08 en el Hito 3.

**Verificación prevista:**

```powershell
.\backend\mvnw.cmd -f .\backend\pom.xml test
.\scripts\smoke-ticket-workflow.ps1
```

El script reproduce: administrador asigna, técnico responde y resuelve, empleado cierra; comprueba rechazo de transición inválida y que la nota interna no aparece al empleado.

## Hito 3 — Kafka y notificaciones

**Historias:** HU-08. **Entregable:** outbox transaccional, tópico `ticket.events.v1`, publicador, `notification-service` con su base lógica, consumidor idempotente y bandeja Angular. Los eventos se validan contra JSON Schema.

HU-08 cubre aquí creación, asignación, estados y comentarios públicos; la notificación de incumplimiento SLA se completa con HU-11 en el Hito 4.

**Verificación prevista:**

```powershell
.\backend\mvnw.cmd -f .\backend\pom.xml verify
kubectl rollout status deployment/notification-service -n helpdesk --timeout=180s
.\scripts\smoke-notifications.ps1
```

El script crea y asigna un ticket, espera la notificación, vuelve a publicar el mismo `eventId` y confirma que no aparece duplicada. La prueba de integración detiene Kafka temporalmente, verifica que el ticket persiste y confirma que el outbox publica al restablecerlo.

## Hito 4 — Políticas SLA y métricas

**Historias:** HU-10, HU-11, HU-12. **Entregable:** políticas por prioridad, vencimientos fijados al crear tickets, proceso periódico de incumplimientos, alertas, tablero y caché Redis con invalidación. El reloj de dominio es inyectable para probar plazos sin esperas reales.

Este hito termina la administración de HU-10 y los checkboxes pendientes de HU-08 y HU-13 asociados a incumplimientos SLA.

**Verificación prevista:**

```powershell
.\backend\mvnw.cmd -f .\backend\pom.xml verify
.\scripts\smoke-sla-metrics.ps1
```

El script crea un ticket de prueba con plazos cortos en entorno local, verifica una alerta por tipo de incumplimiento y compara el tablero antes y después de resolverlo. La suite repite el proceso de vencimiento para comprobar que no duplica eventos.

## Hito 5 — Adjuntos y función de miniaturas

**Historias:** HU-09. **Entregable:** URLs prefirmadas, validación de tipo/tamaño/cantidad, confirmación del objeto, descarga autorizada, SeaweedFS local, función Lambda de miniaturas y prueba local con AWS SAM. Las imágenes de entrada y las miniaturas usan buckets distintos.

**Verificación prevista:**

```powershell
.\backend\mvnw.cmd -f .\backend\pom.xml verify
sam build --template-file .\infra\sam\template.yaml
.\scripts\smoke-attachments-local.ps1
```

`env.local.json` se genera a partir de un ejemplo sin secretos reales y apunta a SeaweedFS local; no se versiona. El script prueba URL prefirmada, subida, HEAD y descarga; luego prepara un evento S3 e invoca `sam local invoke ThumbnailFunction --template-file .\infra\sam\template.yaml --event .\infra\sam\events\s3-object-created.json --env-vars .\infra\sam\env.local.json`. Comprueba que existe la miniatura y que un usuario ajeno no obtiene URL de descarga. La invocación SAM es explícita en local; el disparador automático se valida en la prueba real de AWS.

## Hito 6 — Aplicación completa y entrega local

**Historias:** HU-01 a HU-14. **Entregable:** interfaz Angular final, pruebas de extremo a extremo, manifiestos Minikube, pipeline GitHub Actions, imágenes publicadas y README con instrucciones, datos de prueba, diagrama y video de la demo. Tras el push realizado por el usuario, GitHub Actions compila, prueba, valida contratos y publica imágenes; el script local aplica la versión elegida en Minikube.

**Verificación prevista:**

```powershell
.\backend\mvnw.cmd -f .\backend\pom.xml verify
npm run test --prefix .\frontend -- --watch=false
npm run build --prefix .\frontend
npm run e2e --prefix .\frontend
kubectl apply -k .\infra\k8s\overlays\local
kubectl rollout status deployment/gateway -n helpdesk --timeout=180s
kubectl rollout status deployment/ticket-service -n helpdesk --timeout=180s
kubectl rollout status deployment/notification-service -n helpdesk --timeout=180s
.\scripts\smoke-e2e.ps1
```

La demo completa: empleado crea ticket con captura; administrador asigna; técnico comenta, avanza y resuelve; empleado ve notificación, miniatura, historial y plazos SLA; administrador comprueba el tablero.

## Hito 7 — Prueba limitada en AWS y evidencia para CV

**Entregable:** S3 y Lambda reales configurados con infraestructura como código, carga de una imagen de prueba, miniatura generada, logs y captura de evidencia. El resto de la aplicación permanece local. Los recursos de prueba se eliminan al terminar; no se requiere infraestructura AWS activa durante el desarrollo.

**Verificación prevista:**

```powershell
sam build --template-file .\infra\sam\template.yaml
if (-not $env:AWS_REGION) { throw 'Define AWS_REGION antes de la prueba' }
.\scripts\smoke-aws-thumbnail.ps1 -Region $env:AWS_REGION
```

`smoke-aws-thumbnail.ps1` será entregado con parámetros explícitos; verificará creación de miniatura y registrará los identificadores de recursos para limpieza. `AWS_REGION` debe configurarse para la cuenta de prueba. No se guardan credenciales AWS en el repositorio.

## Criterios de terminado de la versión 1.0

1. HU-01 a HU-14 cumplen sus criterios, incluidos casos de error y permisos.
2. OpenAPI y esquema de eventos representan el comportamiento implementado y pasan validación.
3. Los servicios usan bases lógicas independientes; el outbox y el consumidor toleran reintentos y eventos duplicados.
4. Un tercero puede levantar y probar el proyecto localmente siguiendo el README y los scripts, sin crear recursos AWS pagos.
5. El pipeline está verde y las imágenes usadas en la demo corresponden a un commit identificado.
6. El video y la explicación para CV distinguen con precisión Minikube local de la prueba real con S3 y Lambda.

## Evolución opcional después de 1.0

El despliegue completo en AWS requeriría un ADR nuevo y una estimación de costo: EKS, ECR, RDS PostgreSQL, MSK, ElastiCache, S3 + CloudFront, Application Load Balancer, Keycloak en EKS, Secrets Manager, IAM y CloudWatch. Los contratos REST y Kafka, la separación de datos y las migraciones Flyway se preservan. Este paso se decide según el valor de una demo pública frente al costo y al tiempo operativo; no condiciona la versión 1.0.
