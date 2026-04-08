---
name: Web Platform Project
description: Active project building a React + Spring Boot web frontend for sdrtrunk headless operation, tracked in WEB_PLATFORM_PLAN.md
type: project
---

sdrtrunk is being extended with a full web frontend for headless server deployments. The master plan is in WEB_PLATFORM_PLAN.md.

**Current status (2026-04-07):** Phase 1-5 complete. Phase 6-7 are mostly complete, with remaining verification and polish tracked in WEB_PLATFORM_PLAN.md.

**Phase 2 status:** Complete.

**Source of truth:** Use WEB_PLATFORM_PLAN.md for real-time phase status and remaining work. The open items now live in later phases, including audio-stream verification, recording/JMBE browser verification, reverse-proxy base-path support, theme toggle, and final parity verification.

**Why:** Enable full operator control of sdrtrunk on headless Linux servers without X11/display.

**How to apply:** All work should follow WEB_PLATFORM_PLAN.md conventions — service facade pattern, FxThreadHelper for JavaFX thread dispatch, DTOs in web/dto, controllers at /api/v1, React frontend in web/ directory. Spring Boot runs as library (not bootJar) to preserve org.beryx.runtime packaging.
