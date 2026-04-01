---
name: Web Platform Project
description: Active project building a React + Spring Boot web frontend for sdrtrunk headless operation, tracked in WEB_PLATFORM_PLAN.md
type: project
---

sdrtrunk is being extended with a full web frontend for headless server deployments. The master plan is in WEB_PLATFORM_PLAN.md.

**Current status (2026-04-01):** Phase 1 complete, Phase 2 partially complete. Phase 3-7 not started.

**Phase 2 remaining work:**
- Full channel CRUD with decoder-specific schema fields
- auxiliaryDecoders, recordingTypes, eventLogTypes as explicit API shapes
- Remaining tuner controls (antenna selection, overload state, recording-tuner add/remove)
- All frontend preference pages
- JmbeSettings and DirectorySettings frontend pages
- Verify CRUD changes reflect in Swing UI

**Why:** Enable full operator control of sdrtrunk on headless Linux servers without X11/display.

**How to apply:** All work should follow WEB_PLATFORM_PLAN.md conventions — service facade pattern, FxThreadHelper for JavaFX thread dispatch, DTOs in web/dto, controllers at /api/v1, React frontend in web/ directory. Spring Boot runs as library (not bootJar) to preserve org.beryx.runtime packaging.
