# Pruebas y criterios de calidad

Usa los criterios de cada historia en [`user-stories.md`](user-stories.md) y los comandos de su hito en [`implementation-plan.md`](implementation-plan.md). La suite prevista usa JUnit 5, Mockito y Testcontainers para Java; Angular usa `*.spec.ts` y una prueba de extremo a extremo local.

- Nombra las pruebas unitarias Java `*Test` y las de integración `*IT`. Usa nombres de métodos que describan escenario y resultado, por ejemplo `assign_closed_ticket_rejects_change`.
- Prueba el dominio sin Spring: transiciones, SLA, cálculo de destinatarios y autorizaciones. Inyecta un reloj para evitar esperas reales.
- Usa integración para Flyway/JPA, outbox, Kafka, Redis, seguridad HTTP y almacenamiento S3 compatible. Verifica caída y recuperación de Kafka, duplicación de `eventId` y degradación de Redis.
- Prueba que un empleado no vea tickets ajenos ni notas internas; comprueba `401`, `403`, `404`, `409` y `422` pertinentes.
- La prueba E2E recorre empleado → administrador → técnico → empleado. El entorno local debe poder reproducirla sin recursos AWS pagos.

No hay un porcentaje mínimo de cobertura fijado. Una historia termina cuando pasan sus criterios, pruebas pertinentes, contratos y smoke test del hito.
