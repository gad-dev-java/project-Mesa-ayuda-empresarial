# Estilo Java

Esta guía concreta el estilo de los servicios Java 21. Las versiones y la estructura real se rigen por [`versions.md`](versions.md) y [`architecture.md`](architecture.md).

- Usa UTF-8, cuatro espacios, imports explícitos y nombres descriptivos. Apunta a líneas de 120 caracteres; divide expresiones cuando mejoren la lectura.
- Usa `PascalCase` para tipos, `camelCase` para métodos y campos, y `UPPER_SNAKE_CASE` para constantes. Nombra los casos de uso por la acción: `CreateTicket`, `AssignTicket`.
- Prefiere métodos pequeños, condiciones con nombre y salidas tempranas. Los valores de estado, prioridad y límites pertenecen a enums o constantes, no a cadenas dispersas.
- Mantén invariantes y transiciones en el dominio. Un controlador no valida reglas de negocio y una entidad JPA no decide permisos.
- Usa inyección por constructor. Evita campos mutables compartidos y comentarios que solo repitan el código; explica decisiones difíciles en pruebas o documentación.
- El formateador único es Spotless Maven 3.10.4 con google-java-format 2.0.0, estilo AOSP (cuatro espacios). Ejecuta `.\backend\mvnw.cmd -f .\backend\pom.xml spotless:apply` antes de `.\backend\mvnw.cmd -f .\backend\pom.xml verify`; `verify` comprueba el formato.

Los tipos del dominio deben poder probarse sin iniciar Spring.
