# Repository Guidelines

## Start Here

HU-01 to HU-07 have source code; later stories remain specified in `docs/`. Read `docs/user-stories.md` for scope, `docs/architecture.md` for service boundaries, `docs/contracts/` for REST and Kafka interfaces, `docs/versions.md` for pinned versions, then `docs/implementation-plan.md` for milestone order. These documents take precedence over the thematic guides below. Review and approve documentation changes before implementing a new scope.

## Guide by Task

| Task | Read |
| --- | --- |
| Java code and annotations | [`docs/java-style.md`](docs/java-style.md), [`docs/annotations.md`](docs/annotations.md) |
| Feature or endpoint | [`docs/hexagonal-architecture.md`](docs/hexagonal-architecture.md), [`docs/controllers.md`](docs/controllers.md) |
| DTO or persistence mapping | [`docs/mappers.md`](docs/mappers.md) |
| Error or access path | [`docs/exceptions.md`](docs/exceptions.md) |
| Tests and quality gates | [`docs/testing.md`](docs/testing.md) |
| Logs or tracing | [`docs/logging.md`](docs/logging.md), [`docs/observability.md`](docs/observability.md) |
| Any multi-step change | [`docs/agentic-workflows.md`](docs/agentic-workflows.md) |

## Project Structure & Boundaries

Existing modules are `backend/` (`auth-common`, gateway, ticket and notification services), `frontend/` (Angular), `infra/local/` (Minikube), and `scripts/`. The gateway uses WebFlux/Netty; `auth-common` and business services use Spring MVC. Do not add `auth-common` to the gateway classpath. `lambda/thumbnail/` and other infrastructure arrive in later stories. In `ticket-service`, use `domain/models/` and `domain/exception/`, `application/service/`, `application/policy/`, `application/exception/`, `application/port/in/` interfaces ending in `UseCase`, and `application/port/out/` interfaces ending in `Port`. Controllers depend on use-case interfaces implemented by application services. Keep HTTP DTOs under `infrastructure/adapters/in/rest/dto/request/` or `response/`, one type per file. Domain rules do not import Spring, JPA, Kafka, or AWS; adapters implement application ports. Services own separate data. Update contracts before implementation when an interface changes.

## Commands & Verification

From the repository root in PowerShell, validate the current event schema with `Get-Content .\docs\contracts\events\ticket-event.v1.schema.json -Raw | ConvertFrom-Json | Out-Null`; lint OpenAPI with `npx --yes @redocly/cli lint .\docs\contracts\openapi.yaml` when available. Run `.\backend\mvnw.cmd -f .\backend\pom.xml verify` (tests and Spotless), `npm ci --prefix .\frontend`, `npm run test --prefix .\frontend -- --watch=false`, and `npm run build --prefix .\frontend`. Use `docs/hu-01-local.md` through `docs/hu-07-local.md` for Minikube smoke tests.

## Commits, Pull Requests & Security

Git history and `main`/`develop` exist. Use GitFlow: `main` for stable releases, `develop` for integration, and one `feature/HU-XX-description` branch from `develop` for the requested HU. The agent may prepare branches but must not stage, commit, push, merge, or create PRs; give the owner a proposed commit message and exact commands instead. Never commit credentials, `env.local.json`, or real user data.

These guides adapt [José López's Java/Spring Boot article](https://josealopez.dev/blog/agents-md-java-spring-boot) to this project's architecture and versions.
