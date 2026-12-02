# Historias de usuario: mesa de ayuda empresarial 1.0

Estado: propuesta para revisión. Todas las historias pertenecen a la versión 1.0. Se agrupan por valor funcional; la ejecución sigue las dependencias indicadas en cada HU. Estrategia GitFlow: `main` para versiones estables, `develop` para integración y una rama `feature/HU-XX-descripcion` desde `develop` solo cuando se solicite esa HU. El agente crea la rama y propone el commit; el usuario ejecuta staging, commit, push e integración. Los identificadores son estables aunque cambie el orden de implementación.

## Matriz de estados permitidos

| Estado actual | Acción y actor autorizado | Estado destino | Condición |
| --- | --- | --- | --- |
| `NEW` | ADMIN asigna técnico activo | `ASSIGNED` | Registrar asignación e historial. |
| `ASSIGNED` | Técnico asignado o ADMIN inicia atención | `IN_PROGRESS` | Registrar actor y hora. |
| `IN_PROGRESS` | Técnico asignado o ADMIN espera al usuario | `WAITING_FOR_USER` | El reloj SLA no se pausa. |
| `WAITING_FOR_USER` | Técnico asignado o ADMIN reanuda | `IN_PROGRESS` | Registrar transición. |
| `IN_PROGRESS` | Técnico asignado o ADMIN resuelve | `RESOLVED` | Registrar fecha de resolución. |
| `RESOLVED` | Solicitante o ADMIN cierra | `CLOSED` | Estado final. |
| `RESOLVED` | Solicitante reabre | `IN_PROGRESS` | Mantener historial. |
| `CLOSED` | Ninguna transición | — | No se reabre ni se asigna. |

ADMIN puede realizar acciones de técnico. Reasignar un ticket en `ASSIGNED` o estado activo conserva el estado; las transiciones inválidas devuelven 409 y una repetición no duplica historial.

## Destinatarios de notificaciones

| Evento | Destinatarios | Visibilidad adicional |
| --- | --- | --- |
| `TicketCreated` | Solicitante, como confirmación. | ADMIN ve el ticket nuevo en su cola. |
| `TicketAssigned` | Técnico asignado. | — |
| `TicketStatusChanged` | Solicitante y técnico asignado, excluyendo al actor. | — |
| `PublicCommentAdded` | La otra parte del ticket. | Una nota interna no produce este evento. |
| `TicketSlaBreached` | Técnico asignado, si existe. | ADMIN ve el vencimiento en su tablero. |

El productor fija `recipientUserIds` (puede estar vacío); notificaciones no consulta la base de tickets. Kafka no transporta cuerpos de comentarios ni adjuntos. El contrato asíncrono actual es `docs/contracts/events/ticket-event.v1.schema.json`; todavía no existe un archivo AsyncAPI. «Depende de» señala prerrequisitos para iniciar el trabajo; los checkboxes determinan cuándo se completa cada HU. Varios hitos entregan una parte funcional antes de completar las integraciones de la versión 1.0. En particular, HU-03 necesita políticas SLA precargadas de HU-10, pero no espera su pantalla administrativa.

## P0: flujo principal

### HU-01 — Iniciar sesión y aplicar roles

**Como** usuario de la empresa, **quiero** iniciar sesión, **para** acceder únicamente a las funciones que me corresponden.

**Rama:** `feature/HU-01-auth-roles` · **Prioridad:** P0 · **Depende de:** Ninguna.

**Criterios de aceptación**

- [x] Keycloak autentica mediante OIDC.
- [x] Angular muestra la navegación de `EMPLEADO`, `TECNICO` o `ADMIN`.
- [x] una petición sin token devuelve 401 y una operación sin permiso devuelve 403.
- [x] el backend vuelve a comprobar el rol en gateway y servicios.
- [ ] el backend vuelve a comprobar la pertenencia al recurso en endpoints de tickets; la política está probada, pero su conexión con recursos persistidos corresponde a HU-04.

**Casos borde y errores**

- [x] un token expirado exige nuevo inicio de sesión.
- [x] cambiar el rol en el frontend no concede permisos.
- [x] un usuario deshabilitado no puede iniciar una sesión nueva; un JWT emitido antes de deshabilitarlo puede seguir válido hasta expirar.

**Alcance técnico por capa**

- **Infra/Cloud (Keycloak, Kafka, S3, Lambda, Redis):** Configurar realm, cliente OIDC, roles y cuentas de prueba en Keycloak local.
- **BD/Migraciones (Flyway):** Sin tabla de usuarios en servicios de negocio; Keycloak administra identidades. No hay migración Flyway propia.
- **Contratos (OpenAPI/AsyncAPI):** Declarar seguridad OIDC y respuestas 401/403 en OpenAPI; sin evento.
- **Backend (Spring Boot):** Configurar JWT Resource Server en gateway y servicios; verificar rol y pertenencia en casos de uso.
- **Frontend (Angular):** Integrar inicio de sesión OIDC con PKCE, navegación por rol y nuevo inicio de sesión ante expiración.

### HU-02 — Administrar categorías

**Como** administrador, **quiero** crear y desactivar categorías, **para** clasificar las solicitudes de soporte.

**Rama:** `feature/HU-02-categories` · **Prioridad:** P0 · **Depende de:** HU-01.

**Criterios de aceptación**

- [x] el administrador crea una categoría con nombre único.
- [ ] los empleados solo ven categorías activas al crear tickets; la API y el selector ya filtran, pero el formulario de tickets corresponde a HU-03.
- [ ] una categoría desactivada sigue visible en tickets históricos; la fila se conserva, pero los tickets históricos corresponden a HU-03/HU-04.

**Casos borde y errores**

- [x] nombre vacío o duplicado devuelve 400 o 409.
- [x] un empleado no puede modificar categorías (403).
- [ ] desactivar una categoría usada no borra tickets; la operación solo cambia `active`, pendiente de comprobar con un ticket real en HU-03.

**Alcance técnico por capa**

- **Infra/Cloud (Keycloak, Kafka, S3, Lambda, Redis):** Usar PostgreSQL local existente; sin recurso cloud adicional.
- **BD/Migraciones (Flyway):** Migrar `CATEGORY` con nombre único y campo `active` mediante Flyway de `ticket-service`.
- **Contratos (OpenAPI/AsyncAPI):** GET/POST `/api/v1/categories` y PATCH `/api/v1/categories/{categoryId}` en OpenAPI; sin evento.
- **Backend (Spring Boot):** Implementar alta y desactivación solo para ADMIN; ofrecer lista de categorías activas a usuarios autenticados.
- **Frontend (Angular):** Crear administración de categorías y selector de categorías activas en el formulario de ticket.

### HU-03 — Crear un ticket

**Como** empleado, **quiero** registrar un problema con título, descripción, categoría y prioridad, **para** pedir ayuda al equipo de TI.

**Rama:** `feature/HU-03-create-ticket` · **Prioridad:** P0 · **Depende de:** HU-01, HU-02 y base de HU-10 (políticas SLA precargadas; la pantalla administrativa llega después).

**Criterios de aceptación**

- [x] `POST /api/v1/tickets` devuelve 201 con identificador y estado `NEW`.
- [x] el solicitante se toma del JWT.
- [x] se guardan ticket, historial y evento outbox en una transacción.
- [x] la política SLA vigente fija los vencimientos iniciales.

**Casos borde y errores**

- [x] título, descripción o categoría inválidos devuelven 400.
- [x] categoría desactivada devuelve 422.
- [x] una petición repetida con la misma clave de idempotencia no crea dos tickets.

**Alcance técnico por capa**

- **Infra/Cloud (Keycloak, Kafka, S3, Lambda, Redis):** Usar PostgreSQL local; preparar outbox para su publicación posterior en Kafka.
- **BD/Migraciones (Flyway):** Migrar esquema inicial `TICKET`, `TICKET_HISTORY`, `OUTBOX_EVENT` e `IDEMPOTENCY_REQUEST`; guardar plazos SLA como snapshot.
- **Contratos (OpenAPI/AsyncAPI):** POST `/api/v1/tickets` e `Idempotency-Key` en OpenAPI; `TicketCreated` en JSON Schema de eventos (publicación al activar HU-08).
- **Backend (Spring Boot):** Crear caso de uso transaccional: identidad JWT, categoría y política vigentes, cálculo SLA, historial, outbox e idempotencia.
- **Frontend (Angular):** Crear formulario con título, descripción, categoría y prioridad; mostrar confirmación y ticket creado.

### HU-04 — Consultar y filtrar tickets

**Como** usuario autorizado, **quiero** buscar y abrir tickets, **para** conocer su estado y trabajo pendiente.

**Rama:** `feature/HU-04-ticket-query` · **Prioridad:** P0 · **Depende de:** HU-01 y HU-03; el detalle se enriquece con HU-07, HU-09 y HU-13.

**Criterios de aceptación**

- [x] el empleado ve solo los suyos.
- [x] el técnico ve los asignados.
- [x] el administrador ve todos.
- [x] la lista pagina y filtra por estado, prioridad, categoría y texto.
- [x] el detalle incluye comentarios visibles, adjuntos e historial; comentarios y adjuntos son listas vacías hasta HU-07 y HU-09.

**Casos borde y errores**

- [x] ticket inexistente devuelve 404.
- [x] ticket ajeno devuelve 404 para no revelar su existencia.
- [x] parámetros de paginación fuera de rango devuelven 400.

**Alcance técnico por capa**

- **Infra/Cloud (Keycloak, Kafka, S3, Lambda, Redis):** Sin recurso nuevo; consultar PostgreSQL de tickets.
- **BD/Migraciones (Flyway):** Añadir índices Flyway para filtros, paginación y visibilidad; reutilizar tablas del ticket.
- **Contratos (OpenAPI/AsyncAPI):** GET `/api/v1/tickets` y GET `/api/v1/tickets/{ticketId}` con página/detalle en OpenAPI; sin evento.
- **Backend (Spring Boot):** Implementar filtros y detalle autorizados, paginación y ocultación de notas internas.
- **Frontend (Angular):** Crear lista con filtros y detalle; integrar comentarios, adjuntos e historial cuando lleguen HU-07, HU-09 y HU-13.

### HU-05 — Asignar y reasignar técnicos

**Como** administrador, **quiero** asignar un ticket a un técnico activo, **para** dejar claro quién lo atenderá.

**Rama:** `feature/HU-05-assign-ticket` · **Prioridad:** P0 · **Depende de:** HU-01 y HU-03; HU-08 completa la notificación al técnico.

**Criterios de aceptación**

- [x] el administrador puede listar técnicos activos desde Keycloak.
- [x] asignar `NEW` lo cambia a `ASSIGNED`.
- [x] reasignar conserva el estado activo.
- [x] se registra actor, técnico anterior y nuevo.
- [ ] se emite `TicketAssigned` y el técnico recibe una notificación. HU-05 guarda el evento en el outbox; HU-08 lo publicará y creará la notificación.

**Casos borde y errores**

- [x] usuario que no sea técnico activo devuelve 422.
- [x] ticket `CLOSED` devuelve 409.
- [x] una actualización concurrente conflictiva devuelve 409.
- [x] un no administrador recibe 403.

**Alcance técnico por capa**

- **Infra/Cloud (Keycloak, Kafka, S3, Lambda, Redis):** Configurar cliente de servicio de Keycloak con lectura limitada de técnicos; usar Kafka cuando se active HU-08.
- **BD/Migraciones (Flyway):** Usar `assignee_id`, `version`, historial y outbox del esquema de tickets; sin tabla nueva.
- **Contratos (OpenAPI/AsyncAPI):** GET `/api/v1/technicians`, POST `/api/v1/tickets/{ticketId}/assign` y evento `TicketAssigned`.
- **Backend (Spring Boot):** Consultar técnicos activos con rol TECNICO, asignar/reasignar con bloqueo optimista, auditar y preparar evento.
- **Frontend (Angular):** Crear selector de técnico y acción administrativa de asignación/reasignación.

### HU-06 — Atender, resolver, cerrar y reabrir

**Como** técnico o solicitante, **quiero** avanzar el ticket por estados permitidos, **para** reflejar su progreso real.

**Rama:** `feature/HU-06-ticket-lifecycle` · **Prioridad:** P0 · **Depende de:** HU-03 y HU-05; HU-08 completa la publicación y notificación.

**Criterios de aceptación**

- [x] el técnico asignado puede iniciar, esperar respuesta y resolver.
- [x] el solicitante o administrador puede cerrar uno resuelto.
- [x] el solicitante puede reabrir uno resuelto, que vuelve a `IN_PROGRESS`.
- [x] toda transición registra motivo opcional, actor y hora.
- [ ] se emite `TicketStatusChanged`. HU-06 guarda el evento en outbox; HU-08 lo publicará en Kafka.

**Casos borde y errores**

- [x] transiciones no listadas en la matriz de estados permitidos de este documento devuelven 409.
- [x] un técnico no asignado recibe 403.
- [x] `CLOSED` no puede reabrirse.
- [x] una transición repetida no duplica historial.

**Alcance técnico por capa**

- **Infra/Cloud (Keycloak, Kafka, S3, Lambda, Redis):** Guardar `TicketStatusChanged` en outbox; HU-08 habilita Kafka y su publicación, sin recurso nuevo en HU-06.
- **BD/Migraciones (Flyway):** Usar `status`, `resolved_at`, `version`, historial y outbox del esquema base. `V4__ticket_history_reason.sql` añade `reason VARCHAR(500)` al historial para cumplir el motivo opcional de hasta 500 caracteres sin alterar migraciones aplicadas.
- **Contratos (OpenAPI/AsyncAPI):** POST `/api/v1/tickets/{ticketId}/transition` y evento `TicketStatusChanged`.
- **Backend (Spring Boot):** Implementar máquina de estados y permisos por actor, transición idempotente y registro de historial/outbox.
- **Frontend (Angular):** Mostrar acciones de estado permitidas por rol y estado y actualizar el detalle.

### HU-07 — Conversar y registrar notas internas

**Como** participante de un ticket, **quiero** añadir comentarios, **para** aclarar el problema y registrar la solución.

**Rama:** `feature/HU-07-comments` · **Prioridad:** P0 · **Depende de:** HU-03 y HU-05 para la primera respuesta del técnico; HU-08 completa la publicación.

**Criterios de aceptación**

- [x] solicitante y técnico asignado pueden añadir comentarios públicos.
- [x] técnico y administrador pueden añadir notas internas.
- [x] el solicitante nunca recibe notas internas en la API.
- [x] el primer comentario público del equipo registra `first_responded_at` una sola vez.

**Casos borde y errores**

- [x] comentario vacío o demasiado largo devuelve 400.
- [x] el solicitante no puede crear notas internas (403).
- [x] comentar en `CLOSED` devuelve 409.
- [x] comentarios repetidos con la misma clave de idempotencia no se duplican.

**Alcance técnico por capa**

- **Infra/Cloud (Keycloak, Kafka, S3, Lambda, Redis):** Usar Kafka existente para `PublicCommentAdded` al activar HU-08; sin recurso nuevo.
- **BD/Migraciones (Flyway):** Migrar `ticket_comment` en V5 (evita la palabra reservada SQL `COMMENT`); usar `first_responded_at`, idempotencia y outbox del esquema de tickets.
- **Contratos (OpenAPI/AsyncAPI):** POST `/api/v1/tickets/{ticketId}/comments` y evento `PublicCommentAdded` solo para comentario público.
- **Backend (Spring Boot):** Crear caso de uso de comentarios/notas, visibilidad por rol y primera respuesta única.
- **Frontend (Angular):** Mostrar conversación y editor público o interno según rol; ocultar notas internas a empleados.

### HU-08 — Recibir notificaciones internas

**Como** usuario, **quiero** ver notificaciones de eventos relevantes y marcarlas como leídas, **para** no perder cambios importantes.

**Rama:** `feature/HU-08-notifications` · **Prioridad:** P0 · **Depende de:** HU-03, HU-05, HU-06 y HU-07; HU-11 aporta la notificación SLA final.

**Criterios de aceptación**

- [ ] creación, asignación, comentario público relevante, resolución y vencimiento SLA generan notificaciones para los destinatarios de la tabla de este documento. Los primeros cuatro eventos están verificados; `TicketSlaBreached` espera su productor de HU-11.
- [ ] el administrador ve nuevos tickets y vencimientos en su cola y tablero. La cola de tickets nuevos está verificada; el tablero de vencimientos corresponde a HU-11.
- [x] la lista de notificaciones solo incluye las del usuario autenticado.
- [x] se pueden marcar como leídas.
- [x] un evento Kafka repetido crea una sola notificación por destinatario.

**Casos borde y errores**

- [x] un usuario no puede leer ni marcar notificaciones ajenas.
- [x] si Kafka está temporalmente indisponible, el ticket persiste y el outbox reintenta.
- [x] una nota interna no notifica al solicitante.

**Alcance técnico por capa**

- **Infra/Cloud (Keycloak, Kafka, S3, Lambda, Redis):** Levantar Kafka local y tópico `ticket.events.v1`; desplegar `notification-service` y su PostgreSQL lógico.
- **BD/Migraciones (Flyway):** Migrar `notification` y `processed_event` en la base de notificaciones; consumir outbox de tickets.
- **Contratos (OpenAPI/AsyncAPI):** GET `/api/v1/notifications`, PATCH `/api/v1/notifications/{notificationId}/read` y JSON Schema de los cinco eventos; no existe archivo AsyncAPI.
- **Backend (Spring Boot):** Publicar outbox, consumir eventos con deduplicación por `eventId` y exponer bandeja autorizada.
- **Frontend (Angular):** Crear bandeja con consulta periódica, indicadores y acción de marcar como leída.

## P1: capacidades completas de la versión 1.0

### HU-09 — Adjuntar archivos y ver miniaturas

**Como** participante de un ticket, **quiero** adjuntar capturas o PDF, **para** aportar evidencia sin saturar la base de datos.

**Rama:** `feature/HU-09-attachments` · **Prioridad:** P1 · **Depende de:** HU-01 y HU-03.

**Criterios de aceptación**

- [x] el backend autoriza la solicitud y entrega una URL prefirmada.
- [x] el navegador sube el objeto.
- [x] el backend verifica su existencia antes de registrar el adjunto como listo.
- [x] PNG/JPEG generan miniatura asíncrona mediante la función.
- [x] la descarga exige autorización y usa URL temporal.

**Casos borde y errores**

- [x] archivo mayor de 10 MiB, formato distinto de PNG/JPEG/PDF o sexto adjunto devuelve 422.
- [x] una URL expirada requiere otra.
- [x] una carga incompleta no aparece como adjunto listo.
- [x] un error de miniatura no elimina el original.

**Alcance técnico por capa**

- **Infra/Cloud (Keycloak, Kafka, S3, Lambda, Redis):** Configurar SeaweedFS y buckets separados para originales/miniaturas; ejecutar Lambda con SAM local; S3/Lambda reales solo en prueba limitada.
- **BD/Migraciones (Flyway):** Migrar `ATTACHMENT` para metadatos, estado y clave de objeto; binarios fuera de PostgreSQL.
- **Contratos (OpenAPI/AsyncAPI):** POST de URL prefirmada y confirmación, GET de URL de descarga en OpenAPI; sin evento Kafka.
- **Backend (Spring Boot):** Implementar autorización y límites, adaptador S3, verificación HEAD/tipo/tamaño y registro de adjunto; Lambda crea miniaturas.
- **Frontend (Angular):** Permitir subida directa, mostrar progreso, archivos y miniaturas; renovar URL expirada.

### HU-10 — Configurar políticas SLA

**Como** administrador, **quiero** fijar tiempos de primera respuesta y resolución por prioridad, **para** medir el servicio de soporte.

**Rama:** `feature/HU-10-sla-policies` · **Prioridad:** P1 · **Depende de:** HU-01; la política base precede a HU-03 y el cálculo/visualización se completa con HU-03/HU-04.

**Criterios de aceptación**

- [x] cada prioridad tiene `responseMinutes` y `resolutionMinutes` positivos.
- [x] el sistema calcula y guarda `response_due_at` y `resolution_due_at` al crear el ticket.
- [x] se muestra el plazo y su estado.
- [x] cambiar la política afecta solo a nuevos tickets.

**Casos borde y errores**

- [x] plazos cero, negativos o resolución menor que respuesta devuelven 400.
- [x] un no administrador recibe 403.
- [x] si falta política para una prioridad, no se permite crear el ticket y se informa un error de configuración.

**Alcance técnico por capa**

- **Infra/Cloud (Keycloak, Kafka, S3, Lambda, Redis):** Usar PostgreSQL local; sin recurso cloud adicional.
- **BD/Migraciones (Flyway):** Migrar `SLA_POLICY` y precargar las cuatro prioridades antes de HU-03; `TICKET` guarda vencimientos calculados.
- **Contratos (OpenAPI/AsyncAPI):** GET `/api/v1/sla-policies` y PUT `/api/v1/sla-policies/{priority}` en OpenAPI; sin evento.
- **Backend (Spring Boot):** Validar y administrar políticas; al crear ticket calcular deadlines con reloj inyectable sin recalcular tickets anteriores.
- **Frontend (Angular):** Crear pantalla ADMIN de políticas y mostrar plazos/estado SLA en el detalle.

### HU-11 — Detectar incumplimientos SLA

**Como** administrador y técnico, **quiero** recibir una alerta cuando venza un plazo, **para** intervenir en tickets atrasados.

**Rama:** `feature/HU-11-sla-breaches` · **Prioridad:** P1 · **Depende de:** HU-03, HU-06, HU-07 y HU-10.

**Criterios de aceptación**

- [x] un proceso periódico marca por separado el vencimiento de primera respuesta y resolución.
- [x] inserta historial y evento `TicketSlaBreached`.
- [x] cada tipo de incumplimiento se registra una sola vez por ticket.
- [x] el panel muestra tickets vencidos.

**Casos borde y errores**

- [x] un ticket resuelto antes del plazo no genera vencimiento de resolución.
- [x] una ejecución repetida del proceso no duplica eventos.
- [x] `WAITING_FOR_USER` no pausa el reloj en la versión 1.0.

**Alcance técnico por capa**

- **Infra/Cloud (Keycloak, Kafka, S3, Lambda, Redis):** Usar el programador de `ticket-service` y Kafka existente; sin broker nuevo.
- **BD/Migraciones (Flyway):** Usar banderas de incumplimiento, historial y outbox; añadir índices Flyway sobre vencimientos.
- **Contratos (OpenAPI/AsyncAPI):** Evento `TicketSlaBreached` en JSON Schema y filtro `breached=true` del listado REST; las métricas agregadas corresponden a HU-12.
- **Backend (Spring Boot):** Ejecutar detector periódico idempotente para primera respuesta y resolución; auditar y publicar alerta.
- **Frontend (Angular):** Mostrar tickets vencidos y alertas en panel/listado de técnico y administrador.

### HU-12 — Consultar métricas del servicio

**Como** administrador, **quiero** ver tickets por estado y prioridad, vencidos y tiempo medio de resolución, **para** identificar carga y retrasos.

**Rama:** `feature/HU-12-metrics` · **Prioridad:** P1 · **Depende de:** HU-03, HU-06, HU-11 y HU-14.

**Criterios de aceptación**

- [x] el panel muestra conteos y promedio para un rango de fechas.
- [x] los valores se calculan desde la base de tickets y pueden servirse desde Redis.
- [x] crear un ticket o cambiar estado, prioridad o incumplimiento SLA invalida la caché pertinente; el cambio de prioridad se verifica en BD y su endpoint corresponde a HU-14.
- [x] la respuesta indica la fecha de cálculo.

**Casos borde y errores**

- [x] rango inválido devuelve 400.
- [x] período sin tickets muestra ceros y promedio nulo.
- [x] caída de Redis produce consulta directa a PostgreSQL sin perder disponibilidad de lectura.

**Alcance técnico por capa**

- **Infra/Cloud (Keycloak, Kafka, S3, Lambda, Redis):** Desplegar Redis local como caché; PostgreSQL sigue siendo fuente de verdad.
- **BD/Migraciones (Flyway):** Sin tabla de métricas; añadir índices Flyway para agregaciones por fecha, estado y prioridad.
- **Contratos (OpenAPI/AsyncAPI):** GET `/api/v1/metrics/overview` con fecha de cálculo en OpenAPI; sin evento nuevo.
- **Backend (Spring Boot):** Calcular métricas en `ticket-service`, cachear e invalidar por cambios; consultar PostgreSQL si Redis falla.
- **Frontend (Angular):** Crear tablero ADMIN con conteos, vencidos y promedio de resolución por rango.

### HU-13 — Consultar el historial auditable

**Como** participante autorizado, **quiero** ver la secuencia de acciones de un ticket, **para** entender quién hizo cada cambio y cuándo.

**Rama:** `feature/HU-13-history` · **Prioridad:** P1 · **Depende de:** HU-03, HU-05, HU-06, HU-07 y HU-14; HU-11 aporta los incumplimientos al historial final.

**Criterios de aceptación**

- [ ] el historial ordena creación, asignación, cambio de prioridad, transición, respuesta e incumplimiento SLA por fecha.
- [x] los registros no se editan desde la API.
- [x] las notas internas no se revelan al solicitante.

La primera casilla queda pendiente de la escritura real de `PRIORITY_CHANGED` en HU-14. HU-13 ya ordena y presenta esa acción cuando existe; HU-11 ya escribe los incumplimientos SLA.

**Casos borde y errores**

- [x] un usuario ajeno recibe 404.
- [x] una petición repetida no genera entradas idénticas.
- [x] un evento Kafka duplicado no altera el historial del ticket.

**Alcance técnico por capa**

- **Infra/Cloud (Keycloak, Kafka, S3, Lambda, Redis):** Sin recurso nuevo; leer PostgreSQL de tickets.
- **BD/Migraciones (Flyway):** Reutilizar `TICKET_HISTORY` y su índice `(ticket_id, created_at)`; sin tabla nueva.
- **Contratos (OpenAPI/AsyncAPI):** Exponer historial en GET `/api/v1/tickets/{ticketId}` según OpenAPI; sin evento nuevo.
- **Backend (Spring Boot):** Leer historial inmutable en orden y filtrar información interna por rol.
- **Frontend (Angular):** Mostrar línea de tiempo de acciones en el detalle del ticket.

### HU-14 — Cambiar prioridad con justificación

**Como** administrador, **quiero** corregir la prioridad de un ticket con un motivo, **para** ordenar el trabajo según su impacto.

**Rama:** `feature/HU-14-priority-change` · **Prioridad:** P1 · **Depende de:** HU-03 y base de HU-10.

**Criterios de aceptación**

- [ ] el cambio queda en historial y actualiza métricas.
- [ ] los plazos SLA ya fijados no se recalculan automáticamente, para conservar trazabilidad.
- [ ] el detalle muestra prioridad actual y plazos originales.

**Casos borde y errores**

- [ ] prioridad igual a la actual no crea cambio.
- [ ] motivo vacío devuelve 400.
- [ ] ticket cerrado devuelve 409.
- [ ] un no administrador recibe 403.

**Alcance técnico por capa**

- **Infra/Cloud (Keycloak, Kafka, S3, Lambda, Redis):** Sin recurso nuevo; invalidar Redis de métricas cuando HU-12 esté activo.
- **BD/Migraciones (Flyway):** Usar prioridad, versión e historial del ticket; sin migración adicional.
- **Contratos (OpenAPI/AsyncAPI):** PATCH `/api/v1/tickets/{ticketId}/priority` en OpenAPI; sin evento nuevo.
- **Backend (Spring Boot):** Validar ADMIN, motivo y estado; auditar el cambio sin recalcular plazos SLA e invalidar métricas.
- **Frontend (Angular):** Crear control ADMIN para cambiar prioridad con justificación y mostrar plazos originales.

## Criterios comunes de aceptación

- [ ] Todas las fechas de API y eventos usan UTC en formato ISO 8601; la interfaz las presenta en la zona horaria del usuario.
- [ ] Las escrituras relevantes aceptan `Idempotency-Key` cuando un reintento de red podría duplicar una acción.
- [ ] Las listas se paginan; no se envían contraseñas, tokens ni contenido binario en eventos Kafka o logs.
- [ ] Cada historia entrega pruebas de reglas de dominio, integración y autorización pertinentes, actualiza los contratos y pasa el pipeline antes de integrarse en `develop`; `main` recibe versiones estables.
