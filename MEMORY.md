# Project Memory

This file is a lightweight project-tracking and developer-context log for work that does not yet belong in long-form docs.
File future roadmap items in [WEB_PLATFORM_PLAN.md](/home/quentin/sdrtrunk/WEB_PLATFORM_PLAN.md) or the issue tracker, and relocate stable architecture or user-facing guidance to [README.md](/home/quentin/sdrtrunk/README.md) or [CLAUDE.md](/home/quentin/sdrtrunk/CLAUDE.md).

## Maintenance

- Add short-lived project items here only when they need shared contributor context.
- Use the entry template below for every item so status and ownership stay readable.
- Move finished items to `Completed` and remove them once the information is captured in a permanent doc.

Entry template:

```text
Title: <short item name>
Description: <what changed or needs attention>
Owner: <person/team>
Date: YYYY-MM-DD
Status: Active | Planned | Completed
```

## Active

### Web Platform Rollout
- Title: Web console parity work
- Description: Continue closing the remaining Phase 7 gaps for the embedded React/Spring web console, with focus on RadioReference workflows and final parity verification.
- Owner: Web platform contributors
- Date: 2026-04-03
- Status: Active

## Planned

### RadioReference Workflow UI
- Title: RadioReference web integration
- Description: Implement RadioReference login, browsing, and import workflows in the web UI, then mark the corresponding Phase 7 plan item complete.
- Owner: Web platform contributors
- Date: 2026-04-03
- Status: Planned

## Completed

### Deep-Link Auth Persistence
- Title: Per-tab auth persistence for web console
- Description: Preserved HTTP Basic credentials for the current browser tab and restored deep-link redirects through login so direct route reloads no longer force unexpected re-authentication.
- Owner: Web platform contributors
- Date: 2026-04-03
- Status: Completed
