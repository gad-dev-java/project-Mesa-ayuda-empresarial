# Anotaciones de Spring y Lombok

Aplica estas reglas dentro de la [arquitectura hexagonal](hexagonal-architecture.md), sin convertir las anotaciones en reglas de dominio.

- `@RestController` pertenece al adaptador HTTP; valida DTO de entrada con Bean Validation. Las decisiones de acceso a un ticket se comprueban en el caso de uso aunque exista seguridad declarativa en el controlador.
- Usa inyección por constructor para adaptadores y servicios de aplicación. `@RequiredArgsConstructor` es aceptable allí; evita inyección por campo en producción.
- Delimita `@Transactional` en la operación de aplicación que guarda ticket, historial y outbox. Usa `readOnly = true` para consultas que correspondan. No abras transacciones que crucen servicios.
- Usa `@ConfigurationProperties` para grupos de configuración, con valores locales de ejemplo y sin secretos en el repositorio.
- Lombok reduce código repetitivo en DTO, configuración y adaptadores. Prefiere `record` para DTO inmutables sencillos. No uses `@Data` en entidades JPA ni ocultes las invariantes del dominio detrás de setters generados.
- Los repositorios Spring Data viven en adaptadores de persistencia; el dominio conoce solo puertos.

Las versiones de Lombok y sus procesadores están fijadas en [`versions.md`](versions.md).
