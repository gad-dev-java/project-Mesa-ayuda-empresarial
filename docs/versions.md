# Versiones y política de dependencias

Estado: selección verificada el 2026-11-27. HU-01 materializa la base Maven y Angular; HU-02 incorpora las dependencias JPA, Flyway, MapStruct, Lombok y Testcontainers aplicables. Las versiones de componentes de historias posteriores siguen previstas.

## Versiones directas

| Componente | Versión fijada | Aplicación |
| --- | --- | --- |
| Java | 21 LTS (`--release 21`) | Los tres procesos Spring. Se aceptan actualizaciones de seguridad dentro de Java 21. |
| Apache Maven y Maven Wrapper | 3.9.16 | Construcción reproducible del backend. |
| Spotless Maven | 3.10.4 | Sangría de cuatro espacios, espacios finales y salto de línea final verificados por `mvn verify`. |
| Spring Boot | 4.1.3 | Versión del parent/BOM de Maven para gateway y servicios. |
| Spring Cloud BOM | 2025.1.5 | Gestiona Spring Cloud Gateway Server WebFlux; gateway usa Netty y los servicios usan Spring MVC. Compatible con Spring Boot 4.1.x. |
| Lombok | 1.18.48 | Procesador de anotaciones para reducir código repetitivo fuera del dominio. |
| MapStruct | 1.6.3 | API y procesador de anotaciones para mapeos explícitos entre modelos. |
| lombok-mapstruct-binding | 0.2.0 | Procesador adicional requerido al combinar Lombok moderno y MapStruct. |
| Node.js local y CI | 24.14.0 | Ejecución de Angular, herramientas frontend y construcción de Lambda. Coincide con la versión local comprobada. |
| Angular y Angular CLI | 21.2.26 | Frontend. Todos los paquetes `@angular/*` directos mantienen la misma versión. |
| Prettier / Vitest / jsdom | 3.10.1 / 4.1.12 / 28.1.0 | Formato y pruebas del frontend en HU-01. |
| TypeScript | 5.9.3 | Frontend y fuente de la función Lambda. Angular 21 requiere TypeScript 5.9.x. |
| RxJS | 7.8.2 | Dependencia del frontend, dentro del rango compatible con Angular 21. |
| keycloak-js | 26.2.5 | Cliente OIDC del frontend; su ciclo de versiones es independiente del servidor. |
| Keycloak servidor | 26.8.2 | Imagen local y definición del realm de prueba. |
| PostgreSQL | 18.7 | Imagen `postgres:18.7`; bases lógicas separadas. |
| Apache Kafka | 4.2.2 | Imagen `apache/kafka:4.2.2`, broker local. |
| Redis Open Source | 8.2.11 | Imagen `redis:8.2.11`, línea de soporte extendido. |
| SeaweedFS | 4.55 | Imagen oficial `chrislusf/seaweedfs:4.55`, solo para S3 compatible local. |
| Minikube | 1.39.0 | Clúster local; Kubernetes 1.37.0 como versión objetivo. |
| AWS Lambda | Runtime `nodejs24.x` | La función se escribe en TypeScript 5.9.3 y se empaqueta como JavaScript. El parche del runtime lo gestiona AWS. |
| AWS SDK for Java S3 | 2.59.13 | Cliente S3 y URLs prefirmadas del servicio de tickets en HU-09. |
| AWS SDK for JavaScript S3 | 3.1182.0 | Lectura de originales y escritura de miniaturas en Lambda. |
| Jimp / esbuild | 2.2.2 / 0.28.2 | Redimensionado y empaquetado de Lambda con SAM. |

No se fija una versión separada para Spring Security, Spring Data JPA, Spring Data Redis, Spring for Apache Kafka, Flyway, controlador PostgreSQL, JUnit, Mockito ni Testcontainers: se toma la versión administrada por el BOM de Spring Boot 4.1.3. Ese BOM administra JUnit Jupiter 6.0.3, por lo que las pruebas usarán JUnit 6 y no se añadirá un BOM de JUnit independiente. El broker Kafka y su cliente Java no necesitan compartir el mismo número de versión; las pruebas de integración verificarán el protocolo realmente usado. Las dependencias directas de npm se guardarán con versiones exactas y `package-lock.json`; los contenedores se fijarán además por digest al crear los manifiestos.

Docker, kubectl, AWS SAM CLI y Git se verificarán al iniciar la implementación. No se fija aquí un parche de Docker Desktop, kubectl o SAM porque son herramientas externas al artefacto y se actualizarán con parches de seguridad; el pipeline y los scripts comprobarán su compatibilidad. Las acciones de GitHub Actions se fijarán por SHA en el workflow.

## Uso de Lombok y MapStruct

**Lombok:** permitido para getters, constructores, builders sencillos y logging en DTO, configuración y adaptadores. En las entidades de dominio se prefieren constructores y métodos explícitos que hagan visibles las reglas de estado. No se usa `@Data` en entidades JPA: igualdad, `toString` y relaciones pueden producir comportamientos no deseados.

**MapStruct:** permitido para conversiones estructurales entre solicitud REST, comando de aplicación, modelo de lectura y respuesta REST. Los campos sensibles se listan de forma explícita; una nota interna nunca se expone por un mapeo genérico. Las reglas de transición, autorización y SLA permanecen en casos de uso y dominio. Los mappers de Spring usan `componentModel = spring` y fallan la compilación ante propiedades destino sin mapear.

El compilador Maven incluirá en `annotationProcessorPaths` el procesador de MapStruct, Lombok y `lombok-mapstruct-binding`. Este último es un requisito documentado por MapStruct cuando se combina con Lombok reciente. Se ejecutará una compilación limpia en CI para detectar fallos de generación de código.

## Regla de actualización

1. Una actualización de parche cambia la versión fijada en este documento, el archivo de dependencias o imagen y el lockfile/digest en una misma rama.
2. El pipeline debe completar compilación, pruebas, validación de contratos y demo local relevante antes de integrar.
3. Actualizar Spring Boot exige revisar la compatibilidad de Spring Cloud; actualizar Angular exige revisar Node.js, TypeScript y RxJS. No se mezclan versiones de paquetes `@angular/*`.
4. Una actualización mayor de PostgreSQL, Kafka, Redis o Keycloak requiere prueba de migración y un ADR nuevo si cambia el diseño.
5. El despliegue futuro en AWS conservará las versiones de aplicación y contratos; RDS, MSK y ElastiCache se configurarán con versiones compatibles disponibles en la región elegida cuando se decida realizarlo.

## Fuentes de compatibilidad y versiones

- [Spring Boot: versiones estables](https://docs.spring.io/spring-boot/), [dependencias administradas de Boot 4.1.3](https://docs.spring.io/spring-boot/4.1/appendix/dependency-versions/coordinates.html) y [Spring Cloud 2025.1.5 compatible con Boot 4.1.x](https://spring.io/blog/2026/11/20/spring-cloud-2025-1-5-has-been-released/).
- [Angular: compatibilidad de Node, TypeScript y RxJS](https://angular.dev/reference/versions), [Angular 21.2.26](https://www.npmjs.com/package/@angular/core?activeTab=versions) y [Angular CLI 21.2.26](https://www.npmjs.com/package/@angular/cli?activeTab=versions).
- [Lombok 1.18.48](https://projectlombok.org/changelog) y [MapStruct 1.6.3 con lombok-mapstruct-binding](https://mapstruct.org/documentation/stable/reference/html/).
- [Keycloak 26.8.2 y keycloak-js 26.2.5](https://www.keycloak.org/downloads).
- [PostgreSQL 18.7](https://www.postgresql.org/docs/18/release-18-7.html), [Kafka 4.2.2](https://kafka.apache.org/downloads/), [Redis 8.2 y soporte](https://redis.io/docs/latest/operate/oss_and_stack/install/version-mgmt/), [SeaweedFS 4.55](https://github.com/seaweedfs/seaweedfs/releases).
- [Minikube 1.39.0](https://github.com/kubernetes/minikube/releases) y [AWS Lambda Node.js 24](https://docs.aws.amazon.com/lambda/latest/dg/lambda-nodejs.html).
