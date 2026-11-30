# Logging

Los logs sirven para diagnosticar la demo local y sus procesos asíncronos. No son el historial auditable del ticket, que se guarda en la base de datos.

- Usa SLF4J con argumentos parametrizados: `log.info("Ticket created: {}", ticketId)`. `@Slf4j` de Lombok es válido en adaptadores y servicios de aplicación; evita concatenar datos en mensajes.
- `INFO`: acciones operativas útiles (ticket creado, outbox publicado, job SLA concluido). `WARN`: reintentos o degradación recuperable (Kafka/Redis). `ERROR`: fallo no recuperado en el límite del proceso. No registres la misma excepción al lanzarla y al manejarla.
- Incluye nombres de servicio y acción, `ticketId`/`eventId` cuando existan, y el identificador de correlación configurado en [`observability.md`](observability.md). Evita mensajes por cada consulta rutinaria.
- Nunca registres JWT, credenciales, cuerpos de comentarios, notas internas, archivos, URL prefirmadas ni datos personales. Si se registra `userId`, procede únicamente del principal verificado.
- No construyas un historial de negocio a partir de logs; consulta el historial inmutable del ticket.

Prueba que los caminos de error no expongan secretos y que los reintentos de outbox/consumidor sean identificables.
