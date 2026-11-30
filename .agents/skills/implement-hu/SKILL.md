---
name: implement-hu
description: Implementa exactamente una historia de usuario HU-XX de esta mesa de ayuda en su rama GitFlow, sin hacer commit ni push; comprueba dependencias y pruebas, y explica al final los cambios fuera del frontend.
---

Implementa **solo la HU cuyo identificador indique el usuario** y explica las decisiones como mentor técnico. Una invocación de esta skill corresponde a una HU, no a todas las HU de un hito ni a la versión 1.0 completa. Si el usuario no indica `HU-XX`, pide ese identificador antes de construir. Para revisar documentación sin implementar, sigue `AGENTS.md` y las guías de `docs/`.

## Antes de implementar

1. Lee `AGENTS.md`, **la HU elegida** y los criterios comunes en `docs/user-stories.md`, `docs/architecture.md`, `docs/versions.md`, el hito correspondiente en `docs/implementation-plan.md`, los contratos aplicables y las guías temáticas enlazadas desde `AGENTS.md`. Lee otras HU solo para entender dependencias; no las conviertas en tareas de implementación.
2. Respeta la aprobación de `docs/` exigida por `AGENTS.md`: antes de ella, verifica o corrige documentación, pero no crees `src/`, manifiestos de dependencias, Dockerfiles ni despliegues. Explica al usuario este requisito si impide implementar.
3. Comprueba las dependencias reales. HU-03 requiere la base de políticas SLA de HU-10; si falta, informa qué fundamento mínimo necesita la HU seleccionada, sin implementar la administración completa de HU-10. No avances automáticamente a otra HU.

## Ramas GitFlow

1. Antes de editar, inspecciona `git status --short --branch`, las ramas locales y el historial. No cambies de rama con modificaciones ajenas sin resolver ni sobrescribas ramas existentes.
2. Usa `main` para versiones estables y `develop` para integración. Si no hay repositorio, inicialízalo con `main`. **Git no puede crear `main`, `develop` y una rama `feature/*` reales sin un primer commit**: nunca hagas ese commit por el usuario. Entrégale el mensaje y los comandos del commit inicial; continúa con las ramas cuando el usuario lo haya creado. Si ya existe historial, crea solo las ramas base que falten sin reescribir referencias.
3. Para la HU indicada, crea únicamente su rama `feature/HU-XX-descripcion` desde `develop`, usando el nombre exacto de `docs/user-stories.md`. Verifica la rama activa antes de implementar. No crees por adelantado ramas de las otras HU.
4. No ejecutes `git add`, `git commit`, `git push`, merges ni PR. Al terminar, entrega al usuario un mensaje de commit propuesto y los comandos `git add`/`git commit` con los archivos de esa HU para que él los ejecute.

## Construcción y verificación

1. Implementa únicamente la HU indicada. Usa el hito para conocer el orden y los comandos, no para ampliar el alcance a sus otras HU. Si cambia una interfaz, actualiza primero `docs/contracts/openapi.yaml` o el JSON Schema de eventos; hoy no existe contrato AsyncAPI. Mantén coherentes los checkboxes de la HU elegida.
2. Aplica sus cinco capas de alcance según sean necesarias: infraestructura local con Minikube/Keycloak/Kafka/Redis/SeaweedFS/SAM, migraciones **Flyway**, backend hexagonal, frontend Angular y pruebas. Crea solo la base compartida indispensable para esa HU; no implementes pantallas, endpoints o procesos propios de otra HU. No añadas recursos AWS pagos ajenos al alcance.
3. Valida los casos de éxito, errores y permisos de la HU elegida. Ejecuta los comandos posibles y los smoke tests pertinentes; si un smoke test del hito exige otras HU todavía no implementadas, indícalo en lugar de construirlas. Registra resultados concretos y limitaciones. No declares verificado lo que no pudiste ejecutar.

## Entrega didáctica

Al finalizar, explica el código agregado o modificado **fuera de `frontend/`**: (1) el flujo de la HU desde la entrada HTTP o el evento hasta la respuesta y sus efectos; (2) cada archivo de backend, infraestructura, scripts, contratos, migraciones, configuración, documentación u otra ubicación fuera de `frontend/` que hayas creado o modificado, con su ruta, responsabilidad, funcionamiento y decisiones relevantes; (3) dónde se resolvió cada caso borde; (4) comandos y pasos exactos para probar esa HU localmente en Minikube; y (5) rama activa, estado de Git, mensaje y comandos de commit propuestos. No expliques código, componentes ni archivos de `frontend/` en la entrega, aunque la HU haya requerido implementarlos. Distingue lo implementado de lo pendiente y no continúes con otra HU sin una nueva indicación del usuario.
