# Controladores HTTP

El adaptador REST traduce HTTP a puertos de entrada `application/port/in/*UseCase`; sus implementaciones viven en `application/service/`. El contrato público es [`contracts/openapi.yaml`](contracts/openapi.yaml).

- Valida sintaxis, tipos y límites del DTO de entrada; mapea a un comando de aplicación y llama al caso de uso. Deja las reglas de estado, existencia, pertenencia y rol al caso de uso.
- Coloca cada request y response en su propio archivo bajo `infrastructure/adapters/in/rest/dto/request/` o `infrastructure/adapters/in/rest/dto/response/`. Los comandos internos pertenecen a `application/dto/`; no declares DTO anidados en controladores.
- Mantén separados el mapeo de entrada, la llamada al caso de uso y el mapeo de salida para poder inspeccionar cada paso. Nunca devuelvas entidades JPA ni modelos internos.
- Usa los métodos, rutas, parámetros, paginación y códigos de estado de OpenAPI: por ejemplo, `201` al crear un ticket. No inventes un envoltorio genérico para listas si el contrato define otro formato.
- El backend toma la identidad del JWT validado. Angular solo oculta acciones por comodidad; no otorga permisos.
- Los tickets ajenos se responden como `404` donde lo exige HU-04; las notas internas no aparecen en respuestas para empleados.
- Encauza fallos al manejo común descrito en [`exceptions.md`](exceptions.md). Evita `@ExceptionHandler` locales.

Al cambiar un endpoint, actualiza primero OpenAPI, después el backend y por último Angular; comprueba las respuestas de error además del caso exitoso.
