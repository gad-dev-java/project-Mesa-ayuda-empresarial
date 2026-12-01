# Errores de API

El contrato actual es `ApiError` de [`contracts/openapi.yaml`](contracts/openapi.yaml): `code`, `message`, `timestamp` y `traceId` opcional. No sustituyas este formato por RFC 9457 Problem Details sin actualizar y revisar OpenAPI y el cliente Angular.

- Centraliza la traducción de errores HTTP en cada servicio. Configura también los caminos de seguridad y gateway para que `401` y `403` tengan la misma forma cuando aplique.
- Usa códigos estables para validación (`400`), autenticación (`401`), autorización (`403`), recurso inexistente o no visible (`404`), conflicto de estado/idempotencia (`409`) y regla semántica (`422`), según cada endpoint.
- Una excepción de dominio describe el fallo; el borde HTTP decide su estado. No expongas SQL, rutas internas, trazas de pila ni datos de otro usuario en `message`.
- Por ejemplo, `InvalidCategoryNameException` vive en `domain/exception/`; los fallos por permisos, ausencia o duplicidad de categorías viven en `application/exception/`. El manejador HTTP convierte ambos tipos al `ApiError` del contrato.
- Registra el fallo una sola vez en el límite apropiado. Adjunta el `traceId` disponible para correlacionar la respuesta con logs; no lo tomes de una cabecera arbitraria del cliente.
- Prueba validación, token ausente, rol insuficiente, ticket ajeno y conflicto concurrente contra el contrato.
