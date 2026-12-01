# Límites de la arquitectura hexagonal

Este proyecto adapta la guía de arquitectura por capas del artículo a los límites definidos en [`architecture.md`](architecture.md). Hay dos servicios de negocio: `ticket-service` y `notification-service`; el gateway no contiene reglas de tickets.

| Zona | Responsabilidad | Dependencias permitidas |
| --- | --- | --- |
| `domain/models/`, `domain/exception/` | Estados, transiciones, SLA, invariantes y sus fallos | Java y tipos del dominio |
| `application/port/in/` | Contratos de casos de uso llamados por adaptadores de entrada | Comandos y modelos de aplicación o dominio |
| `application/service/`, `application/policy/`, `application/exception/`, `application/port/out/` | Implementaciones de casos de uso, autorización, salidas y transacciones | Dominio e interfaces propias |
| `infrastructure/adapters/in/` | REST o consumidor Kafka; traducción de entrada | Aplicación y contratos externos |
| `infrastructure/adapters/out/` | JPA, outbox, Redis, Keycloak y S3 | Puertos de aplicación y bibliotecas externas |

El dominio no importa Spring, JPA, Kafka ni AWS. Los adaptadores dependen de los puertos, no al revés. `ticket-service` es dueño de tickets, historial y outbox; `notification-service` posee sus notificaciones y deduplicación. No accedas a tablas del otro servicio.

En `ticket-service`, los comandos propios de los casos de uso viven en `application/dto/`. Los modelos HTTP viven únicamente en `infrastructure/adapters/in/rest/dto/request/` o `infrastructure/adapters/in/rest/dto/response/`; el mapper REST convierte entre ambas capas. Mantén cada DTO en su propio archivo, sin records anidados en controladores o manejadores de errores. Las interfaces de `application/port/in/` terminan en `UseCase`; las de `application/port/out/` terminan en `Port`.

Las invariantes de una entidad, como el nombre válido de `Category`, pertenecen a `domain/models/` y sus excepciones a `domain/exception/`. La falta de permisos, la búsqueda sin resultado y los conflictos entre categorías pertenecen a `application/exception/`; el adaptador REST les asigna códigos HTTP. Cada servicio de `application/service/` implementa uno o varios puertos de entrada `UseCase` y usa puertos de salida `Port` para sus dependencias; los controladores dependen de los puertos de entrada. Las políticas de acceso reutilizables pertenecen a `application/policy/`.

Una escritura de ticket guarda cambios e intención de publicar en una misma transacción local. El publicador entrega desde outbox; el consumidor usa `eventId` para evitar duplicados. Mantén la API síncrona conforme a [OpenAPI](contracts/openapi.yaml) y los mensajes conforme al [esquema de eventos](contracts/events/ticket-event.v1.schema.json).
