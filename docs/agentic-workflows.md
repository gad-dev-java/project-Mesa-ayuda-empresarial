# Flujo de trabajo para contribuyentes y agentes

Este archivo adapta las recomendaciones del artículo al repositorio actual. No exige un equipo de subagentes: una persona o un agente puede realizar el flujo completo.

1. Lee la HU pertinente, la arquitectura, los contratos y la guía temática enlazada desde [`AGENTS.md`](../AGENTS.md). Identifica criterios de aceptación y casos de error antes de editar.
2. Hasta que el propietario apruebe `docs/`, modifica solo documentación. Después, cambia primero OpenAPI o el esquema de evento si la interfaz varía; continúa con backend, frontend y pruebas.
3. Trabaja en una HU por solicitud y en su rama `feature/HU-XX-descripcion` nacida de `develop`. Verifica `main` y `develop`; si el repositorio está vacío, entrega al usuario el primer commit necesario antes de crear ambas ramas reales. No modifiques una migración Flyway ya aplicada: crea la siguiente `Vn__descripcion.sql`. No cruces bases de datos de servicios.
4. Ejecuta los comandos de verificación del hito, registra resultados y revisa el diff. Si una herramienta no está disponible, indícalo con precisión; no afirmes que pasó.
5. No ejecutes `git add`, commit, push, merge ni creación de PR. Entrega al usuario un mensaje de commit y los comandos exactos para añadir y confirmar los archivos de la HU. Para la PR que el usuario gestione, resume decisiones, contratos y pruebas, e incluye capturas cuando cambie la interfaz. Mantén secretos y datos reales fuera del repositorio.

Para cambios que alteren una decisión estructural, documenta el motivo y el compromiso en [`architecture.md`](architecture.md) antes de implementar.
