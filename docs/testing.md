# Pruebas y criterios de calidad

Usa los criterios de cada historia en [`user-stories.md`](user-stories.md) y los comandos de su hito en [`implementation-plan.md`](implementation-plan.md). HU-01 usa JUnit Jupiter 6 administrado por Spring Boot 4.1.3: Surefire ejecuta `*Test` y Failsafe ejecuta `*IT` durante `mvn verify`. Angular usa `*.spec.ts`; las historias con persistencia añadirán Testcontainers y la prueba funcional completa entre actores.

- Nombra las pruebas unitarias Java `*Test` y las de integración `*IT`. Usa nombres de métodos que describan escenario y resultado, por ejemplo `assign_closed_ticket_rejects_change`.
- Prueba el dominio sin Spring: transiciones, SLA, cálculo de destinatarios y autorizaciones. Inyecta un reloj para evitar esperas reales.
- Usa integración para Flyway/JPA, outbox, Kafka, Redis, seguridad HTTP y almacenamiento S3 compatible. Verifica caída y recuperación de Kafka, duplicación de `eventId` y degradación de Redis.
- Prueba el gateway WebFlux con `WebTestClient`: confirma contexto reactivo, 401/403, CORS y reenvío del bearer token; prueba los servicios Spring MVC con `MockMvc`.
- HU-02 usa PostgreSQL real con Testcontainers para verificar Flyway, unicidad de nombres sin distinguir mayúsculas, permisos HTTP, filtrado de activas y desactivación sin borrado.
- HU-03 prueba con PostgreSQL la creación atómica de ticket, historial, outbox e idempotencia; incluye reintentos concurrentes, fallo del outbox, snapshot SLA y autorización HTTP.
- HU-04 comprueba visibilidad por rol en lista y detalle, 404 para ticket ajeno o inexistente, filtros, orden y paginación, parámetros inválidos e historial en PostgreSQL.
- HU-05 comprueba transiciones de asignación en dominio, lectura de técnicos activos, permisos ADMIN, versión optimista, idempotencia, historial y evento de outbox en PostgreSQL. La publicación Kafka y la notificación se prueban en HU-08.
- HU-06 comprueba toda la matriz de transiciones, permisos por actor, reapertura y fecha de resolución, motivo de hasta 500 caracteres, versión optimista, idempotencia, destinatarios y escritura de outbox en PostgreSQL. Kafka queda para HU-08.
- HU-07 comprueba comentarios públicos y notas internas, filtrado en detalle por rol, primera respuesta única, 400/403/404/409, idempotencia y rollback de comentario/reloj/outbox en PostgreSQL. Kafka queda para HU-08.
- Prueba que un empleado no vea tickets ajenos ni notas internas; comprueba `401`, `403`, `404`, `409` y `422` pertinentes.
- La prueba E2E recorre empleado → administrador → técnico → empleado. El entorno local debe poder reproducirla sin recursos AWS pagos.

No hay un porcentaje mínimo de cobertura fijado. Una historia termina cuando pasan sus criterios, pruebas pertinentes, contratos y smoke test del hito.
