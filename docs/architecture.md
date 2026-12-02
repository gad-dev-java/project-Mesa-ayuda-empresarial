# Arquitectura: mesa de ayuda empresarial

Estado: propuesta para revisión. Fecha: 2026-11-27. Versión objetivo: 1.0.

## 1. Objetivo y alcance

La aplicación permite a empleados registrar incidencias de TI y seguir su atención; a técnicos, resolverlas; y a administradores, asignar trabajo y medir el cumplimiento. La versión 1.0 incluye autenticación, roles, tickets, asignación, estados, comentarios públicos y notas internas, historial, adjuntos, notificaciones internas, políticas de SLA, alertas de incumplimiento y métricas. Se entregará por hitos verificables, pero todos estos elementos pertenecen a la versión 1.0.

El entorno principal es local y reproducible. Los servicios Java y las dependencias corren en Minikube. S3 y Lambda se prueban localmente con almacenamiento compatible con S3 y AWS SAM; una validación final puede usar S3 y Lambda reales. El despliegue completo en AWS es una ruta futura, no un requisito de la versión 1.0.

### Actores y permisos

| Actor | Facultades principales |
| --- | --- |
| EMPLEADO | Crear tickets; consultar, comentar y adjuntar en sus propios tickets; cerrar o reabrir un ticket resuelto. |
| TECNICO | Consultar tickets asignados; iniciar, pausar en espera de usuario y resolver; escribir comentarios públicos y notas internas. |
| ADMIN | Consultar todos los tickets; asignar o reasignar técnicos; cambiar prioridad; administrar categorías y políticas SLA; consultar métricas. |

Un administrador también puede ejecutar acciones de técnico. La autorización se comprueba en cada servicio, incluso cuando la solicitud pasa por el gateway.

### Reglas funcionales clave

- Estados: `NEW`, `ASSIGNED`, `IN_PROGRESS`, `WAITING_FOR_USER`, `RESOLVED`, `CLOSED`.
- Transiciones: `NEW -> ASSIGNED -> IN_PROGRESS`; desde `IN_PROGRESS` se puede pasar a `WAITING_FOR_USER` o `RESOLVED`; `WAITING_FOR_USER -> IN_PROGRESS`; `RESOLVED -> CLOSED` o, si el empleado reabre, `RESOLVED -> IN_PROGRESS`. `CLOSED` es final. La reasignación conserva `ASSIGNED` o el estado activo y genera historial.
- La primera respuesta es el primer comentario público de un técnico o administrador. Una nota interna no cuenta como respuesta.
- El SLA usa minutos transcurridos de calendario, sin pausa en `WAITING_FOR_USER`. Al crear el ticket se guardan los plazos calculados con la política vigente. Modificar una política no altera tickets existentes.
- Solo el dueño del ticket, su técnico asignado y administradores pueden leerlo. Las notas internas son visibles solo para técnicos y administradores.
- Para asignar, `ticket-service` consulta un adaptador de directorio respaldado por la API de administración de Keycloak: el destinatario debe existir, estar activo y tener rol `TECNICO`. La interfaz muestra esa lista mediante `GET /api/v1/technicians`.
- Cada cambio de estado, asignación, prioridad o incumplimiento SLA queda en un historial inmutable de la aplicación.
- Solo se aceptan adjuntos de imagen PNG/JPEG o PDF, con límite inicial de 10 MiB por archivo y cinco archivos por ticket. Los objetos se guardan fuera de PostgreSQL.

### Destinatarios de eventos

| Evento | Destinatarios de notificación |
| --- | --- |
| `TicketCreated` | Solicitante, como confirmación. El administrador ve la cola de nuevos tickets. |
| `TicketAssigned` | Técnico asignado. |
| `TicketStatusChanged` | Solicitante y técnico asignado, excluyendo al actor. |
| `PublicCommentAdded` | La otra parte del ticket; una nota interna no produce este evento. |
| `TicketSlaBreached` | Técnico asignado, si existe. El administrador ve el vencimiento en su tablero. |

El productor incluye `recipientUserIds` en el evento para que notificaciones no consulte la base de tickets. El arreglo puede estar vacío. No se incluyen cuerpos de comentarios ni contenido de adjuntos en Kafka.

## 2. Diagramas

### Componentes

```mermaid
flowchart LR
  Browser[Angular en navegador] --> KC[Keycloak OIDC]
  Browser --> GW[Spring Cloud Gateway WebFlux / Netty]
  GW --> TS[ticket-service]
  GW --> NS[notification-service]
  TS --> TDB[(PostgreSQL: tickets)]
  TS --> R[(Redis: métricas y catálogos)]
  TS --> OBJ[(SeaweedFS S3 local / Amazon S3)]
  TS --> K[(Kafka: ticket.events.v1)]
  K --> NS
  NS --> NDB[(PostgreSQL: notificaciones)]
  OBJ --> L[AWS SAM local / AWS Lambda]
  L --> TH[(Bucket de miniaturas)]
  KC -. JWT .-> GW
  KC -. JWT .-> TS
  KC -. JWT .-> NS
```

`ticket-service` y `notification-service` son los dos microservicios de negocio. Gateway, Keycloak, Kafka, Redis, PostgreSQL y almacenamiento de objetos son infraestructura o productos externos. Lambda es una función independiente para procesar imágenes, no un tercer servicio Java.

### Secuencia principal

```mermaid
sequenceDiagram
  actor E as Empleado
  participant A as Angular
  participant I as Keycloak
  participant G as Gateway
  participant T as ticket-service
  participant D as BD tickets
  participant K as Kafka
  participant N as notification-service
  participant DN as BD notificaciones
  E->>A: Iniciar sesión
  A->>I: Authorization Code + PKCE
  I-->>A: Token de acceso
  E->>A: Crear ticket
  A->>G: POST /api/v1/tickets + JWT
  G->>T: Enrutar solicitud
  T->>D: Guardar ticket, historial y outbox en una transacción
  T-->>A: 201 + ticket
  T->>K: Publicar TicketCreated desde outbox
  K->>N: Entregar evento
  N->>DN: Guardar notificación y eventId procesado
  E->>A: Consultar estado
  A->>G: GET /api/v1/tickets/{id}
  G->>T: Consultar ticket autorizado
  T-->>A: Ticket e historial visible
```

La publicación del outbox es asíncrona: crear el ticket no espera a que aparezca la notificación. El frontend consulta las notificaciones periódicamente en la versión 1.0.

### Topología local y evolución cloud

```mermaid
flowchart TB
  subgraph PC[Equipo de desarrollo]
    B[Navegador Angular]
    SAM[AWS SAM CLI: invocación Lambda]
    subgraph MK[Minikube]
      GW[Gateway]
      TS[ticket-service]
      NS[notification-service]
      KC[Keycloak]
      PG[PostgreSQL: bases lógicas separadas]
      KA[Kafka, un broker]
      RE[Redis]
      MI[SeaweedFS: almacenamiento S3 compatible]
    end
    B --> GW
    B --> KC
    GW --> TS
    GW --> NS
    TS --> PG
    TS --> KA
    TS --> RE
    TS --> MI
    KA --> NS
    NS --> PG
    SAM --> MI
  end
```

En AWS, si se decide ampliar el proyecto, Angular pasaría a S3 + CloudFront; las imágenes de los contenedores a ECR; los servicios y Keycloak a EKS; PostgreSQL a RDS; Kafka a MSK; Redis a ElastiCache; el ingreso HTTP a un Application Load Balancer; y los secretos y logs a Secrets Manager y CloudWatch. S3 y Lambda ya conservarían sus contratos. Esta ruta requiere revisar costos, red, seguridad y capacidad antes de activarla. La arquitectura local no afirma disponibilidad ni escalado de producción.

## 3. Decisiones de arquitectura

| ADR | Decisión y motivo | Compromiso |
| --- | --- | --- |
| ADR-01 | Dos microservicios de negocio: tickets y notificaciones. La separación permite demostrar propiedad de datos y eventos asíncronos con un límite funcional claro. | Más despliegue y observabilidad que un monolito modular. No se crean servicios independientes para métricas, adjuntos ni usuarios. |
| ADR-02 | REST para consultas y comandos del frontend; Kafka para eventos de tickets hacia notificaciones. | Las notificaciones son eventualmente consistentes y los consumidores deben tolerar duplicados. |
| ADR-03 | Spring Cloud Gateway Server WebFlux sobre Netty como única entrada HTTP para el frontend. Los servicios de negocio mantienen Spring MVC. | Añade un proceso y dos modelos web; concentra enrutamiento, CORS y la primera validación JWT. La autorización de negocio permanece en los servicios. El gateway no arrastra Spring MVC ni ejecuta un servidor servlet. |
| ADR-04 | Keycloak con OIDC Authorization Code + PKCE para Angular; Spring Security Resource Server valida JWT. `ticket-service` consulta usuarios técnicos mediante un cliente de servicio con permisos de lectura limitados en Keycloak. | Se opera un producto adicional y una integración de directorio, pero se evita implementar emisión y recuperación de credenciales. |
| ADR-05 | PostgreSQL por servicio lógico; Flyway para migraciones. | Una sola instancia local reduce recursos; se prohíben consultas y transacciones cruzadas entre bases de servicios. |
| ADR-06 | Outbox transaccional en `ticket-service`; Kafka con clave `ticketId`; deduplicación por `eventId` en `notification-service`. | Hay un publicador y tablas adicionales. A cambio, un cambio de ticket no pierde su intención de publicar el evento. |
| ADR-07 | Redis para métricas y catálogos de lectura frecuente; PostgreSQL es la fuente de verdad. | Cada cambio pertinente invalida la entrada; una falla de Redis degrada rendimiento sin perder datos. |
| ADR-08 | Adjuntos en SeaweedFS local y S3 real mediante URL prefirmada. Una Lambda procesa solo imágenes y escribe en un bucket de salida separado. | La miniatura puede aparecer después del adjunto. Localmente se reproduce el evento con SAM CLI; se verifica la compatibilidad de URL prefirmada, HEAD y descarga antes de cerrar HU-09. |
| ADR-09 | Minikube es el destino local de despliegue; GitHub Actions valida, construye y publica imágenes. El despliegue al Minikube del usuario se ejecuta localmente. | Un runner hospedado no tiene acceso directo al clúster local. La entrega de imágenes es automática; el despliegue local es reproducible, pero no remoto automático. |
| ADR-10 | GitFlow: `main` representa versiones estables, `develop` integra trabajo y cada HU usa una rama `feature/HU-XX-descripcion` creada desde `develop`. El agente crea la rama solicitada y entrega el mensaje/comandos de commit; el usuario ejecuta staging, commit, push e integración. | Dos ramas base y la integración por HU añaden gestión respecto de una sola rama. No se crean ramas de HU por adelantado. |

### Tecnologías y versiones previstas

Java 21, Spring Boot, Spring Cloud Gateway, Spring Security, Spring Data JPA, Spring for Apache Kafka, Spring Data Redis, Flyway, Lombok, MapStruct, PostgreSQL, Apache Kafka, Redis, Keycloak, Angular con TypeScript/HTML/CSS, Docker, Minikube, SeaweedFS, AWS SAM, S3, Lambda, JUnit Jupiter 6, Mockito, Testcontainers, OpenAPI y GitHub Actions. Las versiones directas y la política para dependencias administradas están fijadas en [`versions.md`](versions.md).

Lombok se limita a clases de infraestructura y DTO donde reduzca código repetitivo; el dominio conserva constructores y métodos explícitos para mostrar sus invariantes. MapStruct transforma DTO, comandos y modelos de lectura con mapeos declarados; no ejecuta reglas de negocio ni decide permisos. La combinación incluye `lombok-mapstruct-binding` como procesador de anotaciones. Se evita `@Data` en entidades JPA y el mapeo automático de notas internas a respuestas visibles para empleados.

## 4. Estructura prevista y diseño interno

```text
backend/
  pom.xml                         # agregador Maven
  mvnw.cmd, mvnw, .mvn/
  auth-common/                     # seguridad servlet compartida por los servicios
  gateway/                         # WebFlux/Netty y seguridad reactiva
  ticket-service/
    src/main/java/.../ticket/
      domain/models/                       # entidades y reglas del dominio
      domain/exception/                    # errores de invariantes del dominio
      application/service/                 # casos de uso
      application/policy/                  # políticas de acceso
      application/exception/               # fallos de los casos de uso
      application/dto/                     # comandos internos
      application/port/in/                 # contratos de casos de uso con sufijo UseCase
      application/port/out/                # interfaces de salida con sufijo Port
      infrastructure/adapters/in/rest/     # controladores, mapeo y dto/request/, dto/response/
      infrastructure/adapters/out/persistence/ # entidades y repositorios JPA
        infrastructure/adapters/out/kafka/   # publicación de eventos de ticket
      infrastructure/adapters/out/s3/      # almacenamiento de adjuntos futuro
      infrastructure/adapters/out/redis/   # caché de lectura futura
      infrastructure/adapters/out/keycloak/ # consulta de técnicos activos (HU-05)
    src/main/resources/db/migration/
    src/test/
  notification-service/
    src/main/java/.../notification/
      domain/
      application/
      infrastructure/adapters/in/kafka/
      infrastructure/adapters/in/rest/
      infrastructure/adapters/out/persistence/
    src/main/resources/db/migration/
    src/test/
frontend/                         # Angular
infra/local/                     # despliegue Minikube inicial de HU-01
lambda/thumbnail/                 # función y pruebas
infra/k8s/base/
infra/k8s/overlays/local/
infra/sam/
  template.yaml
  events/s3-object-created.json
  env.local.example.json
scripts/                          # comandos reproducibles, sin credenciales
.github/workflows/ci.yml
README.md
docs/
```

El dominio no importa tipos HTTP, JPA, Kafka o AWS. Los casos de uso dependen de interfaces pequeñas (`TicketRepository`, `EventOutbox`, `AttachmentStorage`, `TechnicianDirectory`, `Clock`); los adaptadores implementan esas interfaces. Esto aplica inversión de dependencias y facilita pruebas. Cada clase tiene una responsabilidad concreta; nuevas formas de almacenar adjuntos o publicar eventos se agregan como adaptadores sin cambiar las reglas del ticket. `notification-service` usa la misma separación en una escala menor.

HU-01 añade `auth-common` como biblioteca servlet interna de `ticket-service` y `notification-service`, no como servicio ni base de datos. Comparte la conversión de roles del JWT, la política de rutas autenticadas y el formato de 401/403 entre esos servicios. El gateway tiene su propia configuración reactiva de Spring Security y la misma interpretación de roles; así no incorpora Spring MVC por dependencia transitiva. Cada proceso valida el JWT por separado. `GET /api/v1/session` pertenece a `ticket-service`; el gateway solo lo enruta. HU-04 aplica la política de pertenencia a tickets persistidos.

HU-02 incorpora `CATEGORY` a la base lógica `ticket` mediante Flyway. El gateway enruta la API de categorías; `ticket-service` mantiene la validación, la autorización de ADMIN para escrituras y la persistencia. La desactivación cambia `active` sin borrar la fila, de modo que los futuros tickets conserven su referencia. El despliegue local crea la base `ticket` en la misma instancia PostgreSQL que Keycloak, sin compartir tablas.

HU-04 consulta `TICKET` mediante un puerto de lectura: la lista aplica la visibilidad en SQL antes de contar y paginar; el detalle comprueba `TicketAccessPolicy` y responde 404 tanto para un ID ajeno como para uno inexistente. El orden es `created_at DESC, id DESC`; la búsqueda literal en título y descripción evita que `%` y `_` actúen como comodines. Flyway añade índices para las rutas de lectura habituales. El historial procede de `TICKET_HISTORY`; comentarios y adjuntos permanecen como listas vacías hasta sus HU respectivas, sin anticipar sus tablas ni permisos.

HU-05 usa `ticket-service` para consultar técnicos activos con el cliente de servicio `helpdesk-directory`. Su cuenta en Keycloak tiene solo `realm-management/view-users` y `view-realm`; el cliente solicita el scope opcional `kc-admin-api`, requerido por la API administrativa en Keycloak 26.8.2. El backend filtra usuarios deshabilitados. La asignación verifica `expectedVersion` y actualiza `assignee_id`, estado y versión con un `UPDATE` condicional; historial, respuesta idempotente y `TicketAssigned` en outbox comparten la transacción. La llamada al directorio ocurre durante esa transacción, una decisión sencilla para esta demo que debe revisarse si la latencia del directorio crece. HU-08 publica el evento y genera la notificación.

HU-06 aplica la matriz de estados del documento en `TicketLifecycle` y comprueba los permisos del actor en `TicketTransitionPolicy`. La API exige `expectedVersion` para detectar escrituras concurrentes; una clave idempotente repite la misma respuesta sin otro cambio. `RESOLVED` fija `resolved_at`, `CLOSED` lo conserva y la reapertura lo limpia. Estado, versión, historial y evento `TicketStatusChanged` se guardan en una transacción local; HU-08 publica el outbox. El motivo opcional del contrato admite 500 caracteres y no cabe en `old_value`/`new_value` de 255: Flyway V4 añade `ticket_history.reason VARCHAR(500)`, manteniendo las migraciones previas intactas.

HU-07 guarda comentarios en `ticket_comment` mediante Flyway V5. La lectura filtra `INTERNAL` en SQL antes de formar el detalle: solo el técnico asignado y el administrador pueden verlo. El caso de uso bloquea la fila de ticket para serializar comentarios con cierres y la primera respuesta, fija `first_responded_at` solo para la primera respuesta pública del equipo y reserva la clave de idempotencia en la misma transacción. Solo comentarios públicos producen `PublicCommentAdded` en outbox; el evento contiene identificador y destinatarios, nunca el texto. HU-08 publica el outbox en Kafka.

HU-13 usa el `TICKET_HISTORY` y el índice `(ticket_id, created_at)` existentes. Cada comentario crea una entrada de historial en la misma transacción que el comentario y el outbox; el primer comentario público del equipo que fija `first_responded_at` se registra como `FIRST_RESPONSE`. Los siguientes son `PUBLIC_COMMENT_ADDED` y las notas privadas `INTERNAL_NOTE_ADDED`. El historial almacena el ID del comentario, nunca su texto. La consulta ordena por `created_at, id` y excluye las notas privadas en SQL para el solicitante; la autorización del ticket sigue devolviendo 404 a terceros. Repetir una clave idempotente evita una segunda escritura. Kafka solo alimenta notificaciones en otra base y no modifica `TICKET_HISTORY`. No se requiere migración ni evento nuevo. HU-14 escribe las entradas `PRIORITY_CHANGED`.

HU-08 añade un publicador programado en `ticket-service`: lee lotes pendientes del outbox, envía cada evento a `ticket.events.v1` con clave `ticketId` y fija `published_at` solo después de la confirmación del broker. Un fallo deja el registro pendiente para reintento; si la confirmación se pierde tras la escritura, Kafka puede entregar un duplicado. `notification-service` consume el evento con reintentos, valida su versión y tipo, y guarda `processed_event` junto con las notificaciones en una transacción PostgreSQL. El índice único de `eventId` evita duplicados incluso tras una reentrega. REST consulta y marca solo filas cuyo `recipient_id` coincide con el `sub` del JWT; las notificaciones ajenas responden 404. Angular consulta la bandeja cada diez segundos. El broker local es único y efímero; el entorno no garantiza persistencia del log Kafka después de reiniciar el pod. La publicación de incumplimientos SLA y su tablero llegarán en HU-11.

## 5. Modelo de datos

```mermaid
erDiagram
  CATEGORY ||--o{ TICKET : clasifica
  SLA_POLICY ||--o{ TICKET : snapshot_al_crear
  TICKET ||--o{ TICKET_COMMENT : contiene
  TICKET ||--o{ ATTACHMENT : contiene
  TICKET ||--o{ TICKET_HISTORY : registra
  TICKET ||--o{ OUTBOX_EVENT : emite
  CATEGORY {
    uuid id PK
    string name
    boolean active
  }
  SLA_POLICY {
    string priority PK
    int response_minutes
    int resolution_minutes
    datetime updated_at
  }
  TICKET {
    uuid id PK
    string title
    string description
    string status
    string priority
    uuid requester_id
    uuid assignee_id
    uuid category_id FK
    datetime created_at
    datetime first_responded_at
    datetime response_due_at
    datetime resolution_due_at
    int response_sla_minutes
    int resolution_sla_minutes
    datetime resolved_at
    boolean response_breached
    boolean resolution_breached
    int version
  }
  TICKET_COMMENT {
    uuid id PK
    uuid ticket_id FK
    uuid author_id
    string visibility
    string body
    datetime created_at
  }
  ATTACHMENT {
    uuid id PK
    uuid ticket_id FK
    uuid uploader_id
    string original_name
    string content_type
    long declared_size
    long actual_size
    string object_key
    string state
    datetime created_at
    datetime upload_expires_at
    datetime ready_at
  }
  TICKET_HISTORY {
    uuid id PK
    uuid ticket_id FK
    uuid actor_id
    string action
    string old_value
    string new_value
    string reason
    datetime created_at
  }
  OUTBOX_EVENT {
    uuid id PK
    uuid ticket_id FK
    string event_type
    json payload
    datetime created_at
    datetime published_at
  }
  IDEMPOTENCY_REQUEST {
    uuid id PK
    uuid user_id
    string request_key
    string operation
    string request_hash
    json response_body
    datetime created_at
  }
```

`IDEMPOTENCY_REQUEST` tiene restricción única `(user_id, operation, request_key)`; repetir la misma solicitud devuelve el resultado guardado y reutilizar la clave con otro contenido devuelve 409. `notification-service` posee una base lógica distinta: `notification(id, recipient_id, ticket_id, event_id, type, text, read_at, created_at)` y `processed_event(event_id, processed_at)`. Los identificadores de usuario proceden de Keycloak; ninguna base local guarda contraseñas de usuarios de la aplicación. Keycloak usa su propia base lógica. Flyway aplica `V1` a `V6` en tickets y `V1` en notificaciones; nunca se edita una migración ya aplicada.

HU-03 reserva la clave de idempotencia en PostgreSQL dentro de la misma transacción que inserta ticket, historial y evento outbox. La restricción única serializa reintentos concurrentes del mismo usuario y clave; un contenido distinto devuelve 409. Se precargan cuatro políticas SLA para calcular los vencimientos con un reloj inyectable y guardar minutos y fechas como snapshot. HU-08 publica el outbox en segundo plano; crear un ticket no requiere Kafka.

HU-10 expone `GET /api/v1/sla-policies` y `PUT /api/v1/sla-policies/{priority}` solo para `ADMIN`. La actualización valida plazos positivos y resolución no menor que respuesta, y hace UPSERT con `updated_at` en `sla_policy`; así puede restaurar una prioridad ausente. `TicketService` consulta la política vigente al crear cada ticket, pero nunca recalcula los snapshots de tickets anteriores. El detalle muestra un estado informativo derivado de `response_due_at`, `resolution_due_at`, `first_responded_at` y `resolved_at` frente al reloj del navegador.

HU-11 ejecuta un detector SLA configurable en `ticket-service`. Bloquea por lotes los tickets vencidos con `FOR UPDATE SKIP LOCKED` para que dos instancias no registren el mismo incumplimiento. Considera tardía una primera respuesta o resolución ocurrida después del plazo, incluso si la tarea se ejecuta más tarde; `WAITING_FOR_USER` no pausa el reloj. Marca la bandera, incrementa la versión optimista, inserta historial y evento `TicketSlaBreached` en outbox dentro de una transacción. Un índice único del historial refuerza la regla de un registro por tipo. El historial usa el UUID cero como actor del proceso automático y el evento usa `actorUserId: null`; el técnico asignado es el único destinatario de la alerta. ADMIN y TECNICO consultan los vencidos con `GET /api/v1/tickets?breached=true`, respetando su visibilidad habitual. Las métricas agregadas y Redis corresponden a HU-12.

HU-12 calcula el resumen desde `ticket-service` para un rango de fechas de creación inclusivo en UTC. PostgreSQL conserva la fuente de verdad; Redis almacena respuestas temporales de lectura. Una revisión global de métricas en PostgreSQL aumenta mediante trigger al insertar o eliminar tickets y al cambiar estado, prioridad, resolución o banderas SLA. La clave Redis incluye esa revisión y el rango, de modo que cualquier lectura posterior a un cambio usa otra clave; las antiguas caducan por TTL. Esto cubre el cambio de prioridad de HU-14. La revisión global invalida también rangos no afectados: simplifica la coherencia para esta demo, a costa de menos aciertos de caché. Cada consulta lee la revisión en PostgreSQL y, si Redis falla, calcula directamente desde PostgreSQL. El promedio se toma sobre tickets del rango actualmente resueltos o cerrados y con `resolved_at` presente.

HU-14 expone `PATCH /api/v1/tickets/{ticketId}/priority` solo para ADMIN. El caso de uso exige motivo, versión esperada y clave idempotente; bloquea el ticket y rechaza `CLOSED` o una versión obsoleta. Una prioridad distinta actualiza prioridad y versión e inserta `PRIORITY_CHANGED` con valores anterior/nuevo y motivo en la misma transacción. La prioridad igual devuelve el detalle sin nueva entrada ni incremento de versión. El `UPDATE` solo toca prioridad y versión: conserva los snapshots y vencimientos SLA originales. El trigger de HU-12 incrementa la revisión de métricas tras un cambio real; la siguiente lectura usa una clave Redis distinta, sin acoplar el caso de uso a Redis. No hay migración Flyway ni evento Kafka nuevo.

## 6. Contratos, seguridad y configuración

- API pública: [`contracts/openapi.yaml`](contracts/openapi.yaml). Los servicios internos no exponen tablas ni entidades JPA.
- Eventos: [`contracts/events/ticket-event.v1.schema.json`](contracts/events/ticket-event.v1.schema.json). Tópico `ticket.events.v1`, clave `ticketId`, entrega al menos una vez. El consumidor guarda `eventId` junto con la notificación para hacer el procesamiento idempotente.
- Los tokens JWT se validan en gateway y servicios; el servicio comprueba pertenencia y rol. Angular no decide permisos de negocio.
- Deshabilitar un usuario en Keycloak bloquea nuevos inicios de sesión. Un JWT ya emitido puede seguir siendo válido hasta su expiración; el realm local usa un plazo corto y la interfaz exige iniciar sesión de nuevo al expirar.
- Las URLs prefirmadas se emiten solo después de validar identidad, ticket, tipo y tamaño solicitado. Antes de marcar un adjunto como listo, el backend consulta el objeto y vuelve a comprobar tipo y tamaño reales; si no cumplen, rechaza y elimina el objeto. Los buckets de entrada y miniaturas son distintos para evitar invocaciones recursivas.
- HU-09 reserva hasta cinco adjuntos `READY` o `PENDING` no expirados por ticket. La subida usa URL PUT de cinco minutos con `Content-Type` firmado; completar comprueba HEAD, tamaño, MIME y firma del archivo antes de marcar `READY`. La URL GET dura dos minutos. Una miniatura ausente o fallida no oculta el original. La invocación SAM local es explícita; el disparador automático se probará con AWS real en el hito 7.
- Variables locales: URL de Keycloak, credencial del cliente de lectura del directorio, JDBC por servicio, Kafka bootstrap, Redis, endpoint SeaweedFS/S3, nombres de buckets y credenciales de desarrollo. Se documentarán en un archivo de ejemplo, sin secretos reales. En AWS se usarían IAM y Secrets Manager. Nunca se versionan claves AWS, tokens ni contraseñas reales.
- Local: Minikube, un broker Kafka, una instancia PostgreSQL con bases separadas y SeaweedFS. Lambda se prueba con SAM CLI y evento S3 reproducible. La prueba real en AWS es independiente y temporal.

## 7. Pruebas y calidad

| Nivel | Qué verifica | Herramientas |
| --- | --- | --- |
| Unitarias | Transiciones de estado, roles, SLA, cálculo de destinatarios, invalidación lógica de caché | JUnit Jupiter 6, Mockito, reloj inyectable |
| Integración | Migraciones, repositorios, outbox, Kafka, Redis, deduplicación y autorización HTTP | Testcontainers, Spring Boot Test |
| Contratos | OpenAPI, esquema JSON de eventos y compatibilidad de consumidores | Validador OpenAPI/JSON Schema en CI |
| Frontend | Formularios, rutas, estados y permisos visibles | Pruebas Angular |
| Extremo a extremo | Empleado crea ticket; administrador asigna; técnico responde y resuelve; empleado ve notificación, SLA y adjunto | Navegador automatizado y entorno local |
| Calidad | Formato, análisis estático y construcción reproducible | Maven, Angular CLI, SonarQube opcional después de gates básicos |

Se documentarán tiempos y resultados observados, sin afirmar escalabilidad de producción a partir de pruebas locales. La definición de terminado exige criterios de aceptación de historias, pipeline verde, actualización de contratos y demo reproducible.

## 8. Referencias técnicas

- [Spring Cloud Gateway Server WebFlux](https://docs.spring.io/spring-cloud-gateway/reference/spring-cloud-gateway-server-webflux/starter.html)
- [Spring Security Resource Server JWT: reactivo](https://docs.spring.io/spring-security/reference/reactive/oauth2/resource-server/jwt.html) y [servlet](https://docs.spring.io/spring-security/reference/servlet/oauth2/resource-server/jwt.html)
- [Spring for Apache Kafka](https://docs.spring.io/spring-kafka/reference/kafka.html)
- [Keycloak Admin REST API](https://www.keycloak.org/docs-api/latest/rest-api/index.html)
- [AWS S3: carga con URL prefirmada](https://docs.aws.amazon.com/AmazonS3/latest/userguide/PresignedUrlUploadObject.html)
- [AWS Lambda: miniaturas desde S3](https://docs.aws.amazon.com/lambda/latest/dg/with-s3-tutorial.html)
- [AWS SAM local invoke](https://docs.aws.amazon.com/serverless-application-model/latest/developerguide/serverless-sam-cli-using-invoke.html)
- [Amazon EKS](https://docs.aws.amazon.com/eks/latest/userguide/what-is-eks.html), [Amazon MSK](https://docs.aws.amazon.com/msk/latest/developerguide/what-is-msk.html)
