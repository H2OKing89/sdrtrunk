---
description: "Use when updating sdrtrunk web audit docs, security notes, release-readiness reports, or WEB_PLATFORM_PLAN status. Covers evidence standards, source-of-truth files, and how to keep audit findings aligned with implementation."
name: "Audit And Plan Docs"
applyTo: ["WEB_PLATFORM_PLAN.md", "WEB_SECURITY_NOTES.md", "WEB_CONSOLE_AUDIT_PLAYBOOK.md", "WEB_CONSOLE_AUDIT_REPORT*.md"]
---

# sdrtrunk Audit And Plan Documentation

## Source Of Truth

- Verify claims against active source under `src/main/java/io/github/dsheirer/web/` and `web/src/`.
- Treat `build/`, `bin/default/`, and `web/dist/` as generated or copied outputs unless the document is explicitly about build artifacts.
- For API-shape claims, check the backend controllers and OpenAPI generation flow before treating generated files as canonical.

## Status Discipline

- Separate shipped behavior from future-phase work in [WEB_PLATFORM_PLAN.md](../WEB_PLATFORM_PLAN.md).
- Do not describe an unchecked plan item as missing if the implementation has already landed; update the plan checkbox or status text in the same change.
- Do not mark a finding as resolved without source evidence, tests, or an explicit scope change documented in the file.

## Findings Quality

- Distinguish bugs, stale documentation, missing tests, security gaps, and future-phase work.
- When refreshing an audit report, update the audit date or status-refresh line so readers can tell which findings were re-verified.
- State whether a conclusion came from source review, tests, or runtime validation. Do not imply live verification that did not happen.

## Cross-Document Sync

- When implementation status changes, update every affected doc in the same change: plan checkbox, audit report, and security notes if the behavior changes auth, CORS, CSP, transport posture, or persistence of sensitive data.
- Keep route names, controller names, topic paths, and auth descriptions consistent across the plan, playbook, and audit report.

## Generated Artifacts

- If the implementation changes OpenAPI-covered endpoints or DTO shapes, note whether `npm run generate-api` is required or was run.
- Prefer documenting the generation workflow over hand-editing generated artifacts to make the docs appear current.