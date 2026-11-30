# Observabilidad local

La versión 1.0 necesita diagnósticos reproducibles en Minikube, sin infraestructura de monitoreo paga. [`contracts/openapi.yaml`](contracts/openapi.yaml) ya reserva `traceId` opcional en `ApiError`.

- Correlaciona petición, gateway y servicio mediante un identificador de traza. Si se incorpora Micrometer Tracing con puente OpenTelemetry, usa `traceparent` de W3C y el MDC para añadir `traceId`/`spanId` a los logs; no escribas estos valores manualmente en cada mensaje.
- Propaga contexto a llamadas HTTP salientes. Para Kafka y trabajo asíncrono, transmite un identificador de correlación seguro y restáuralo al procesar; no dependas de que el MDC del hilo original sobreviva.
- Obtén `userId` solo del JWT validado. No aceptes baggage o cabeceras de cliente como identidad confiable.
- Expón health/readiness para gateway y servicios. Mide como mínimo tickets creados, pendientes de outbox, fallos de publicación, eventos duplicados y ejecuciones del job SLA; evita etiquetas por usuario o ticket.
- En la demo, muestra un `traceId` desde un error de API hasta sus logs y un evento desde outbox hasta notificación. Si se añade una dependencia de tracing, fija su gestión en [`versions.md`](versions.md) antes de implementarla.
