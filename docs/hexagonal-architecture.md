# Límites de la arquitectura hexagonal

Este proyecto adapta la guía de arquitectura por capas del artículo a los límites definidos en [`architecture.md`](architecture.md). Hay dos servicios de negocio: `ticket-service` y `notification-service`; el gateway no contiene reglas de tickets.

| Zona | Responsabilidad | Dependencias permitidas |
| --- | --- | --- |
| `domain/` | Estados, transiciones, SLA e invariantes | Java y tipos del dominio |
| `application/` | Casos de uso, autorización de recurso, puertos y transacciones | Dominio e interfaces propias |
| `adapters/in/` | REST o consumidor Kafka; traducción de entrada | Aplicación y contratos externos |
| `adapters/out/` | JPA, outbox, Redis, Keycloak y S3 | Puertos de aplicación y bibliotecas externas |

El dominio no importa Spring, JPA, Kafka ni AWS. Los adaptadores dependen de los puertos, no al revés. `ticket-service` es dueño de tickets, historial y outbox; `notification-service` posee sus notificaciones y deduplicación. No accedas a tablas del otro servicio.

Una escritura de ticket guarda cambios e intención de publicar en una misma transacción local. El publicador entrega desde outbox; el consumidor usa `eventId` para evitar duplicados. Mantén la API síncrona conforme a [OpenAPI](contracts/openapi.yaml) y los mensajes conforme al [esquema de eventos](contracts/events/ticket-event.v1.schema.json).
