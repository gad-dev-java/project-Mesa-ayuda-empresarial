# Mapeos entre modelos

Usa MapStruct para conversiones estructurales. El dominio y los casos de uso deciden qué datos puede ver cada rol; un mapper no consulta repositorios ni toma decisiones de autorización.

- Separa los mapeos de REST a comando/respuesta de los mapeos de dominio a entidad JPA. Usa nombres direccionales como `toCommand`, `toResponse`, `toDomain` y `toEntity`.
- Configura `componentModel = "spring"` y falla la compilación ante propiedades destino sin mapear. Declara explícitamente campos con nombres distintos y campos excluidos.
- No copies notas internas, datos de otros usuarios, tokens ni contenido binario a una respuesta pública por coincidencia de nombres. Construye vistas distintas para empleado y personal técnico cuando corresponda.
- Mantén los mappers sin I/O, reloj, cálculos SLA ni lógica de negocio. Prueba los mapeos que protegen datos o transforman campos; no añadas pruebas que solo repitan asignaciones triviales.
- Incluye MapStruct, Lombok y `lombok-mapstruct-binding` en los procesadores Maven según [`versions.md`](versions.md); verifica una compilación limpia en CI.

El contrato de salida siempre prevalece sobre la forma de la entidad persistida.
