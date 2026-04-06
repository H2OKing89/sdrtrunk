# Project Guidelines

This repository combines a legacy Swing/JavaFX desktop application with an embedded Spring Boot REST and WebSocket layer plus a React web console. Start with [CLAUDE.md](../CLAUDE.md) for the build and runtime overview, and check [WEB_PLATFORM_PLAN.md](../WEB_PLATFORM_PLAN.md) before adding or expanding web-platform features.

## Build and Test

- Use Java 25 with the existing preview and incubator flags from [build.gradle](../build.gradle); do not remove or bypass them.
- The frontend under [web/](../web/) requires Node.js 20.11 or newer.
- Prefer Gradle as the source of truth for test runs because it already includes the required JVM args for preview features and Mockito.
- If you change backend API shapes, regenerate the tracked TypeScript client with `cd web && npm run generate-api`.

## Architecture

- Spring Boot is embedded as a library inside the desktop application. Do not introduce `@SpringBootApplication`, `bootJar`, or `bootRun` assumptions.
- Keep the existing boundary intact: controllers call service facades, and service facades own thread dispatch and DTO mapping.
- Many domain models are JavaFX-thread-affine or Swing-EDT-affine. Snapshot live collections before streaming them, and route mutations through the existing FX-thread or EDT helpers instead of touching live models from request threads.
- Treat [src/main/java/io/github/dsheirer/web/](../src/main/java/io/github/dsheirer/web/) and [web/src/](../web/src/) as the source of truth. Ignore built or copied outputs under [build/](../build/) and [bin/default/](../bin/default/) unless the task explicitly targets generated artifacts.

## Conventions

- Follow existing Java style: `m`-prefixed instance fields, constructor injection, one public type per file, and GPL headers on new Java source and test files.
- Keep DTOs and REST-facing service signatures free of JavaFX types such as `ObservableList` and `Property` wrappers.
- The generated client under `web/src/api/generated/` is checked into git when present and should not be edited by hand; regenerate it from the backend OpenAPI spec.
- For web work, do not add endpoints, pages, or DTOs that are outside the current phase without first updating [WEB_PLATFORM_PLAN.md](../WEB_PLATFORM_PLAN.md).

## Area-Specific Guidance

- Web platform rules: [.github/instructions/web-platform.instructions.md](./instructions/web-platform.instructions.md)
- DTO mapping rules: [.github/instructions/dto-mapping.instructions.md](./instructions/dto-mapping.instructions.md)
- Test conventions: [.github/instructions/testing.instructions.md](./instructions/testing.instructions.md)
- Audit and plan doc rules: [.github/instructions/audit-docs.instructions.md](./instructions/audit-docs.instructions.md)
- Security and audit context: [WEB_SECURITY_NOTES.md](../WEB_SECURITY_NOTES.md), [WEB_CONSOLE_AUDIT_PLAYBOOK.md](../WEB_CONSOLE_AUDIT_PLAYBOOK.md), and [WEB_CONSOLE_AUDIT_REPORT.md](../WEB_CONSOLE_AUDIT_REPORT.md)