---
description: "Implement a plan-listed sdrtrunk web platform item end to end. Use when a task should stay within WEB_PLATFORM_PLAN scope and cover backend, frontend, generated client, tests, and plan updates."
name: "Implement Web Phase Item"
argument-hint: "Phase item, checkbox text, or scoped web feature to implement"
agent: "agent"
---
Implement this sdrtrunk web platform task end to end: ${input:phaseItem:for example "Phase 7 reverse-proxy base-path support"}

Use [WEB_PLATFORM_PLAN.md](../../WEB_PLATFORM_PLAN.md) as the scope authority and [CLAUDE.md](../../CLAUDE.md), [web-platform.instructions.md](../instructions/web-platform.instructions.md), [dto-mapping.instructions.md](../instructions/dto-mapping.instructions.md), and [testing.instructions.md](../instructions/testing.instructions.md) as implementation rules.

Required workflow:

1. Confirm the requested item exists in the current plan or explain what plan update is required before implementation.
2. Identify the minimal end-to-end slice across backend, frontend, DTOs, live transport, and docs.
3. Edit source-of-truth files only under `src/main/java/io/github/dsheirer/web/` and `web/src/` unless the task explicitly targets generated or built artifacts.
4. If backend API shapes or OpenAPI-covered endpoints change, run `cd web && npm run generate-api` and keep generated outputs in sync.
5. Add or update focused tests using the repo's existing Gradle and frontend test conventions.
6. Update the relevant checkbox or descriptive status in [WEB_PLATFORM_PLAN.md](../../WEB_PLATFORM_PLAN.md) when the implementation is complete.
7. Summarize what was implemented, which tests were run, and any remaining phase-aligned follow-ups.

Keep the implementation phase-aligned, minimal, and consistent with existing controller → service facade → DTO boundaries.