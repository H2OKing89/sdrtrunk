# sdrtrunk Web Console Audit Playbook

## Purpose

This document defines what a proper audit for the sdrtrunk web console should contain, what areas must be reviewed, and which end-to-end flows must be exercised before the audit can be considered complete.

This is not only a UI review checklist.

An audit for this project has to cover the full chain:

- browser route and page behavior,
- API contract correctness and idempotency,
- service facade behavior and concurrent mutation handling,
- thread-bound model mutation rules,
- persistence, migration, and reload behavior,
- live transport and session lifecycle behavior,
- operational workflows from entry point to final user outcome.

## What Every Audit Document Must Contain

Every audit document should include all of the following sections.

### 1. Objective

- What is being audited.
- Why the audit is being done.
- What questions the audit is expected to answer.
- Whether the audit is parity-focused, correctness-focused, release-readiness-focused, security-focused, or architecture-focused.

### 2. Scope

- In-scope routes, APIs, services, transports, and runtime behaviors.
- Out-of-scope areas.
- Branch or commit being audited.
- Environment used for the audit.
- Any assumptions or known limitations.
- Which companion docs and commit or tag baseline were treated as canonical.

### 3. System Inventory

- Route inventory.
- Backend controller and service-facade inventory.
- Live transport inventory listing the exact STOMP topics, binary WebSocket paths, and chunked media paths in scope.
- Expected payload shapes, publish cadence, keepalive or heartbeat behavior, and backpressure behavior for each live transport.
- Persistence touchpoints such as playlist XML, icon files, preferences, and local storage.
- Upgrade and version-skew inventory covering persisted schema compatibility and frontend-to-backend compatibility.

### 4. Audit Method

- How the audit was performed.
- Whether it included source review, manual UI testing, API inspection, test execution, multi-session testing, long-running session testing, E2E execution, or desktop parity comparison.
- What evidence was collected.

### 5. Findings

- Concrete findings ordered by severity.
- Each finding should state the problem, impact, reproduction path, workaround, and likely root cause.
- Each finding should include category, regression risk, and security dimension when applicable.
- Each finding should distinguish between a bug, a design gap, a validation gap, a missing test, a documentation gap, a performance issue, or a security issue.

### 6. Surface-by-Surface Assessment

- What each audited surface currently does.
- What is correct.
- What is incomplete.
- What is inconsistent with the backend, the desktop behavior, or the platform plan.
- What surface-specific risks exist beyond the reusable surface template.

### 7. Cross-Cutting Assessment

- Validation.
- Error handling.
- Loading and empty states.
- Routing.
- Concurrency and race conditions.
- Dirty-form handling.
- Accessibility and responsiveness.
- Persistence and reload.
- Upgrade and migration behavior.
- Security, CORS, CSP, and origin policy.
- Observability.
- Live transport lifecycle.
- Performance.
- Test coverage.

### 8. End-to-End Results

- Which E2E flows were executed.
- Which passed.
- Which failed.
- Which could not be executed and why.

### 9. Risk Summary

- Release risk.
- Data-loss risk.
- Regression risk.
- Operational risk.
- Concurrency and integrity risk.
- Security risk.

### 10. Recommended Actions

- Immediate fixes.
- Near-term follow-ups.
- Structural or architectural follow-ups.
- Testing gaps that must be closed.
- Migration, compatibility, or security hardening follow-ups.

## Audit Principles

An audit for this repo should follow these principles.

1. Review behavior, not just code shape.
2. Check end-to-end outcomes, not only isolated components.
3. Validate the browser, API, transport, and service-facade layers together.
4. Treat desktop parity as conceptual parity, not literal UI duplication.
5. Separate current correctness from future roadmap items.
6. Prefer root-cause findings over cosmetic observations.
7. Exercise contention, double-submit, and long-running session behavior, not only a single happy-path tab.

## Repo-Specific Audit Inventory

This section lists the current web-console surfaces that should be covered by a complete audit.

### Route Inventory

#### Monitoring

- `/dashboard`
- `/monitoring`
- `/tuners`
- `/spectrum`
- `/spectrum/:tunerId`
- `/map`

#### Configuration

- `/channels`
- `/channels/:id`
- `/aliases`
- `/aliases/:listName`
- `/channel-maps`
- `/broadcasts`
- `/playlists`

#### Assets

- `/icons`
- `/recordings`
- `/recordings/viewer`

#### Integrations

- `/integrations/radioreference`

#### System

- `/settings`
- `/settings/:section`
- `/diagnostics`

#### Authentication and Fallback

- `/login`
- authenticated redirect behavior
- unauthenticated redirect behavior
- not-found behavior

### Backend Surface Inventory

The audit should verify at least these backend domains.

- auth and security config
- system
- channels
- tuners
- aliases
- channel maps
- broadcasts
- playlists
- icons
- recordings
- diagnostics
- RadioReference integration
- preferences and settings
- spectrum streaming
- audio playback and streaming
- STOMP event delivery

### Live Transport Inventory

The audit should explicitly inventory the transports below, even if the current frontend only consumes a subset of them.

#### STOMP and SockJS Session Baseline

- `/ws/stomp`
- broker prefix `/topic`
- client-to-server prefix `/app`
- current frontend reconnect delay is 5 seconds
- no explicit STOMP heartbeat is configured in the current client or server code, so idle-session and proxy behavior must be tested explicitly

#### STOMP Topics

- `/topic/system/status` — `SystemStatusDTO`, periodic snapshot every 2 seconds
- `/topic/events` — `DecodeEventDTO[]`, batched, up to 500 items per flush, cadence controlled by the event batch preference
- `/topic/events/{channelUuid}` — `DecodeEventDTO`, one event per message for the selected channel
- `/topic/calls` — `CallDTO`
- `/topic/channels/state` — `ChannelStateDTO`, published on channel events
- `/topic/channels/signal` — `SignalQualityDTO`, published at most 4 Hz and only when a tracked value changed
- `/topic/tuners/state` — `TunerDTO[]` snapshots on tuner changes and periodic snapshot cycles
- `/topic/streams` — `BroadcastStateDTO[]` snapshots of configured broadcast outputs
- `/topic/map/entities` — `MapEntityDTO[]` snapshots
- `/topic/jmbe/status` — `JmbeStatusDTO` status and progress updates
- `/topic/calibration/status` — `CalibrationStatusDTO` status and progress updates

#### Raw Binary WebSocket

- `/ws/spectrum?tunerId=<id>`
- frame rate defaults to 20 frames per second
- frame layout is big-endian: int64 center frequency Hz, float32 sample rate Hz, uint16 bin count, then float32 bins
- current implementation sends synchronously to each open session and does not maintain a per-session backpressure queue, so slow-consumer behavior must be tested explicitly

#### Chunked Media Streams

- `/api/v1/audio/stream/all`
- `/api/v1/audio/stream/{channelUuid}`
- transport is chunked HTTP `audio/mpeg`, not a separate audio WebSocket in the current implementation
- silent MP3 keepalive is sent on idle streams to keep the browser audio pipeline alive
- bounded incoming and per-consumer queues drop old or late audio when backpressure builds up

### Security and Origin Policy Baseline

- CORS allow-origins are configured via `web.cors.allowed-origins` for `/api/**`, `/ws/stomp`, and `/ws/spectrum`
- when auth is enabled, `/api/**` requires Basic auth but `/ws/**` is currently permitted without auth in the existing LAN-oriented deployment model
- CSRF is disabled in the current stateless security configuration
- no explicit CSP policy is configured in the current web package, so the audit should record the effective browser security headers rather than assume they exist

### Persistence Inventory

The audit should explicitly check whether writes survive reload and whether they are reflected in the desktop-side canonical models.

- playlist XML-backed entities
- preferences
- icon metadata and icon files
- recording-related local files
- any generated or imported assets

### Upgrade and Version Inventory

- playlist XML compatibility across versions
- preference compatibility across versions
- active playlist save and reload behavior after upgrade
- frontend bundle versus backend API and controller compatibility
- generated client and OpenAPI drift
- stale browser asset or cached bundle behavior after backend upgrades

## Reusable Surface Review Template

Use this template once for every audited surface. The domain checklists later in this document should only add surface-specific checks or deviations from this template, not restate it.

### Access and Navigation

- Can the user reach the surface from the sidebar or a valid deep link?
- Does the route load with the expected state?
- Does direct navigation work after a full browser refresh?
- Do redirects behave correctly when authenticated and unauthenticated?
- Are cross-links to related surfaces present and useful?

### Read and Refresh Behavior

- Does the page load the right data?
- Are loading states clear?
- Are empty states clear?
- Are stale or partial states visible?
- Do refresh, polling, or manual reload behaviors behave correctly?

### Mutation, Idempotency, and Bulk Operations

- Can the user create, update, and delete where the feature implies CRUD?
- Are validations enforced in both frontend and backend?
- Are optimistic or post-save states correct?
- Is query invalidation or refetch behavior correct?
- Is a double-submit, retry, or refresh replay safe?
- Are bulk, multi-select, clone, or import operations covered where the surface exposes them?
- Does the UI guide the user into the next logical step after save?

### Live Transport and Session Lifecycle

- Does live data render correctly?
- Do subscriptions or streams start and stop correctly on mount, unmount, and route change?
- Does the UI recover after reconnect?
- Are stale live sessions cleaned up?
- Does the page handle missing live data gracefully?
- Does a long-running session remain stable without unbounded subscription or memory growth?

### Concurrency and Conflict Handling

- What happens when two tabs or sessions edit the same entity?
- What happens when an entity is deleted, renamed, or reassigned while its detail view is open?
- What happens when related writes race, such as playlist save versus broadcast or alias mutation?
- Are conflicts surfaced clearly rather than silently overwriting state?

### Persistence, Reload, and Migration

- Do saved changes survive route change?
- Do saved changes survive browser refresh?
- Do saved changes survive app restart where relevant?
- Does desktop-side canonical data reflect the changes?
- Do older or migrated data files load safely?
- Is frontend and backend version skew detected, tolerated, or failed clearly?

### Error Handling and Recovery

- Are API failures surfaced clearly?
- Are validation failures distinguishable from system failures?
- Are destructive actions confirmed?
- Are partial-save or follow-up failures visible?
- Can the surface recover cleanly from stale selection, disconnect, or missing data?

### UX Safety and Dirty State

- Is the surface operationally useful, or only informational?
- Does it expose the depth expected by the domain?
- Does it preserve the desktop mental model where appropriate?
- Is it responsive enough for desktop and smaller widths?
- Is it keyboard-usable?
- Are unsaved changes protected on navigation, route changes, browser back, and refresh?

### Plan and Wiring Completeness

- Is this surface's route registered in `App.tsx` and does it match the plan's route table?
- Does the page component make actual API calls, or does it render without any backend connection?
- Are all STOMP topics the plan assigns to this surface subscribed to and consumed?
- Is there any live-data the plan describes for this surface that the frontend silently discards?
- Does any part of this surface depend on a backend endpoint that does not exist in the current controllers?

### Accessibility

- Form controls labeled.
- Focus order sane.
- Errors announced visibly and clearly.
- Clickable controls not dependent on color only.
- Tables and interactive controls understandable to assistive tech.

## Cross-Cutting Areas Every Audit Must Cover

These are not route-specific. A complete audit should always include them.

### 1. Authentication and Session Handling

- login flow
- redirect-to-login behavior
- redirect-back-after-login behavior
- unauthorized response handling
- logout behavior
- direct-link behavior after session expiry
- simultaneous sessions or tabs do not leak or confuse auth state

### 2. API Contract Integrity and Idempotency

- frontend DTOs align with controller payloads
- required fields enforced consistently
- nullable fields handled safely
- write-only fields treated correctly
- route parameter encoding and decoding handled correctly
- mutation endpoints behave safely under double-submit, retry, or refresh replay

### 3. Service Facade Correctness and Concurrency

- controller delegates to the correct facade
- facade mutates the correct canonical model
- JavaFX-thread or headless behavior is respected
- save scheduling happens when required
- alias, broadcast, playlist, and channel cross-model side effects are handled
- concurrent mutation scenarios are tested because the web layer is proxying into a singleton in-process model
- write paths do not silently discard data they do not understand: verify that update operations only remove or replace the fields they are responsible for, and preserve fields whose types are not handled by the current write implementation — a write path that removes all existing data before writing a new subset will silently destroy data for any field type it does not recognise

### 4. Live Transport Lifecycle

- exact STOMP topics and stream paths match the documented inventory
- actual payloads match expected shapes
- reconnect, resubscribe, and cleanup behavior is correct
- no explicit STOMP heartbeat configuration is noted and tested, rather than assumed away
- backpressure behavior is understood for spectrum and audio transports
- long-lived sessions do not accumulate duplicate subscriptions or stale streams

### 5. Desktop Parity at the Workflow Level

- monitoring surfaces remain operational, not passive
- configuration editors expose enough depth for real use
- web route structure preserves desktop intent without copying desktop window mechanics

### 6. Upgrade, Migration, and Version Skew

- playlist XML and preference data load safely across versions
- stale frontend assets or cached bundles fail clearly when incompatible with the backend
- the audit records whether there is an explicit frontend-versus-backend version handshake
- reload, save, and restart behavior remains safe after migration or upgrade

### 7. UX Safety and Dirty-State Handling

- dirty forms warn before navigation or refresh
- delete and destructive actions are confirmed appropriately
- stale detail pages fail clearly when their backing entity changes or disappears

### 8. Observability and Diagnostics

- actionable user-facing error messages
- logs for failures that matter operationally
- warnings for orphaned or invalid live sessions where applicable
- diagnostics surface reflects real runtime state

### 9. Performance and Stability

- unnecessary refetches avoided
- large tables remain usable
- live subscriptions do not multiply unexpectedly
- route transitions do not leave stale state behind
- long-running sessions remain stable
- large assets such as icons, map layers, or recordings behave reasonably

### 10. Security, Origin Policy, and Safety

- destructive actions are guarded
- server-side validation exists for unsafe names or paths
- uploads reject invalid file types or invalid names
- paths and identifiers are encoded safely
- CORS policy is verified for `/api/**`, `/ws/stomp`, and `/ws/spectrum`
- current unauthenticated `/ws/**` exposure is explicitly evaluated against the deployment threat model
- CSRF posture is documented
- CSP, frame, and other browser security headers are verified, especially if absent
- unsupported operations fail clearly instead of silently corrupting data
- **browser storage audit**: identify exactly what the frontend persists in `localStorage`, `sessionStorage`, and cookies — auth tokens in `localStorage` are accessible to any same-origin script and are a stored-XSS risk; session tokens in `localStorage` do not benefit from `HttpOnly`; verify each persisted item is necessary, minimal, and cleared on logout
- **token lifetime and expiry handling**: verify the frontend handles 401 responses correctly after token expiry — does it redirect to login, silently retry with a refresh token, or silently fail with a broken UI?
- **logout completeness**: verify that logout clears all client-side auth state (localStorage, sessionStorage, in-memory stores) and that a refreshed tab does not re-authenticate automatically from stale storage

### 11. Accessibility and Responsiveness

- keyboard navigation works
- focus behavior remains sane after route transitions and modal interactions
- responsive layout does not hide critical controls or status
- assistive-technology semantics remain understandable for tables, editors, and live regions

### 12. Test Coverage

- unit or service coverage for mutation-heavy logic
- frontend build and type coverage
- manual scenario coverage for live workflows
- E2E coverage for high-value user journeys

### 13. Feature Wiring and Plan Completeness

This area explicitly hunts for things that look implemented but are actually disconnected, and for planned features that were skipped entirely. Use [WEB_PLATFORM_PLAN.md](WEB_PLATFORM_PLAN.md) as the canonical source of what should exist.

**Route and page completeness**

- For every route declared in WEB_PLATFORM_PLAN.md, verify it is registered in `App.tsx` and resolves to a real component.
- For every component listed in the plan's directory structure, verify it exists and is actually reachable from a route or a parent component.
- Identify any routes in `App.tsx` that have no corresponding plan entry — these may be undocumented additions or renamed paths.

**Backend endpoint completeness**

- For every controller method listed in WEB_PLATFORM_PLAN.md, verify it exists in the corresponding Java controller and that the path and HTTP method match.
- Identify any controller endpoints that exist in Java but are not listed in the plan — these may be unplanned additions or post-plan changes that were never documented.

**Frontend-to-backend wiring**

- For every API call in `client.ts` or generated client files, verify the corresponding backend endpoint exists and responds with a compatible payload.
- For any API function in `client.ts` that is never called from a component or hook, record it as a potential orphaned client method.
- Verify that TypeScript DTO types in the frontend match actual backend response shapes for the surfaces being audited.

**STOMP topic subscription completeness**

- For every STOMP topic listed in the transport inventory, verify whether the frontend subscribes to it, and if so, which component or hook holds the subscription.
- Identify any topics that are published by the backend but not consumed by the frontend — these represent live-data features that are dark in the current UI.
- Identify any topics that the frontend subscribes to but the backend never publishes — these would silently never deliver data.
- Pay particular attention to `/topic/recordings`, which the plan describes as a real-time notification for new completed recordings; verify whether the recording list has any live-update wiring or relies on polling only.

**Implementation versus plan deviations**

- Record any deliberate deviations from the plan that are visible in the implementation. For auth specifically: the plan described HTTP Basic auth as the target, but the current implementation uses JWT bearer tokens issued by `POST /api/v1/auth/token`. Confirm the actual mechanism in use, record it, and evaluate whether the frontend auth state machine is correctly wired to it — look for mismatches between what the login page submits, what the interceptor attaches on each request, and what the backend enforces.
- Record any preference categories, settings sections, or feature flags that are listed in the plan but have no corresponding UI section or backend endpoint.
- Confirm whether rate limiting on mutation endpoints, as described in the plan, is enforced in the current code and whether it behaves correctly.
- Confirm whether the virtual recording tuner (`POST /tuners/recordings`, `DELETE /tuners/recordings/{id}`) is surfaced in the frontend and that add/remove flows are correctly wired.

**Dead UI and orphaned endpoints — finding types to call out explicitly**

- *Dead UI*: a page or component that renders correctly but makes no API calls, consumes no STOMP data, and produces no visible state from the backend. The page appears to work but is wired to nothing real.
- *Orphaned endpoint*: a backend controller method that exists and returns valid data but is never called by any frontend code in the current build.
- *Skipped STOMP topic*: a topic the backend publishes but the frontend has no subscription for, resulting in real-time updates that are silently discarded.
- *Plan stub*: a route, component file, or API client method that exists structurally but has no meaningful implementation — a placeholder that was never fleshed out.
- *Auth model drift*: the frontend client is wired for one authentication mechanism while the backend enforces a different one, creating a mismatch that may not fail visibly but silently degrades security or usability.
- *Defensive frontend lock*: a UI control, form field, or save action that is disabled, locked, or replaced by a warning because the underlying backend write path cannot safely handle the data. These patterns indicate a backend correctness gap rather than an intentional feature reduction. Hunt for `disabled`, `locked`, `read-only`, or warning banners that mention the API or the backend's inability to persist something — then verify whether the backend limitation is real or whether the lock is an unnecessary workaround for a bug that was never fixed.

**OpenAPI spec drift procedure**

Run this check after any backend endpoint change or before a release to confirm the tracked spec and generated client are current.

1. Start the backend with `./gradlew run -Psdrtrunk.web.enabled=true`.
2. Regenerate the tracked spec from the live server: `OPENAPI_INPUT=http://127.0.0.1:18080/api/v1/openapi.json npm run generate-api` (from the `web/` directory).
3. Run `git diff web/specs/openapi.json` to see whether the tracked spec has drifted from the live server's current contract.
4. If there is drift, inspect whether it is additive (new endpoints not yet in the client), breaking (changed paths or payloads), or editorial (description changes only).
5. Additive drift means new backend endpoints have no generated client methods — record as orphaned endpoints and run the gap sweep to check whether the hand-written `client.ts` already covers them.
6. Breaking drift means the generated client and hand-written DTO types may be misaligned with the actual response shapes — check each changed path individually against the corresponding `client.ts` interface.
7. Commit an updated `web/specs/openapi.json` and re-run `npm run generate-api` to regenerate `web/src/api/generated/` if drift is real and not just a server state artifact.

**Gap sweep procedure**

Run this sweep whenever a new surface ships or when the backend and frontend have diverged significantly.

1. **Extract the full backend endpoint list.**
   Grep all `@GetMapping`, `@PostMapping`, `@PutMapping`, `@DeleteMapping`, and `@PatchMapping` annotations from every controller under `web/controller/`, capturing the class-level `@RequestMapping` prefix and the method-level path.  This is the ground truth for what the server accepts.

2. **Extract the full frontend API surface.**
   Grep all `apiClient.get`, `apiClient.post`, `apiClient.put`, `apiClient.delete`, and `apiClient.patch` calls in `web/src/api/client.ts` (the hand-written wrapper) and in `web/src/api/generated/sdk.gen.ts` (the generated client).  Normalize both lists to the path strings only.

3. **Cross-reference: backend → frontend.**
   For every backend path from step 1, verify whether it appears in the frontend API surface from step 2.  Any backend path that is absent in the frontend and is not intentionally server-internal is an *orphaned endpoint* — record it.

4. **Cross-reference: frontend → backend.**
   For every frontend API call from step 2, verify the corresponding backend path and HTTP method exists.  Any frontend call with no backend counterpart indicates a drift or a stale stub — record it.

5. **Check page-level call counts.**
   For each file under `web/src/pages/`, count how many times it imports or calls API client functions or STOMP hooks.  Pages with zero or one call are candidates for *dead UI* and deserve closer inspection.

6. **STOMP topic cross-reference.**
   Extract all `convertAndSend` target strings from `WebEventBridgeService.java` (and any other bridge services that publish to topics).  Extract all `useStompSubscription` topic arguments from frontend hooks and page components.  Subtract the subscribed set from the published set: the remainder is *skipped STOMP topics* — topics whose data is silently discarded by the current frontend.

7. **Categorize and triage.**
   For each gap found, classify it as one of the finding types above, assess severity (data invisible to user, missing feature, stale polling where live is available, or truly dark endpoint), and decide whether to fix immediately, defer, or document as a known limitation in the audit report.

## Surface Audit Checklist

Apply the reusable surface template above to every domain below. The bullets here are additional domain-specific checks that should be layered on top of that template.

### Dashboard

- status cards reflect real backend values
- refresh behavior correct
- links to monitoring and configuration surfaces make sense
- no misleading summary values
- `/topic/system/status` and related summary signals stay aligned with REST snapshots

### Monitoring / Now Playing

- active channel list correctness
- handoff into channel detail works
- live event history streams correctly
- live message history streams correctly
- audio playback entry points work
- per-channel topic changes do not leave stale subscriptions behind
- empty and reconnect states handled

### Channels

- channel list loads correctly
- create flow seeds a channel correctly
- post-create handoff into channel detail works
- detail page loads by UUID and by numeric fallback when applicable
- start and stop work
- delete works safely
- decoder defaults load correctly
- editor mutations persist correctly
- stale detail pages fail clearly when a channel is deleted elsewhere
- signal-quality and live-detail panels behave correctly when channel is active

### Tuners

- discovered tuners load correctly
- enable and disable work
- retune works
- hardware-specific controls only show when supported
- spectrum linkage works
- tuner snapshots from `/topic/tuners/state` align with REST state
- recording or virtual tuner behavior is correct if supported

### Spectrum

- tuner route selection works
- encoded tuner IDs work
- live spectrum stream works
- leaving the route cleans up the spectrum socket cleanly
- slow-consumer and reconnect behavior is understood
- capture or export controls work if present
- no broken behavior when a tuner disappears

### Map

- entity plotting works
- follow and center behavior work
- live `/topic/map/entities` snapshots reconcile correctly with persisted map view settings
- map view persistence works
- delete and clear behaviors work
- missing location data handled safely

### Aliases

- alias list navigation works
- alias CRUD works
- identifier editing works for supported types
- unsupported identifier types are preserved safely
- list reassignment behavior is correct
- concurrent edits from multiple tabs fail clearly rather than silently clobbering
- color handling is correct
- action rendering is accurate

### Channel Maps

- list and selection work
- create, edit, clone, and delete work
- range validation is correct
- persistence survives reload

### Broadcasts

- type-specific fields render correctly
- required-field validation changes by type
- write-only secret behavior is safe
- alias-list routing works
- rename updates broadcast-channel identifiers correctly
- concurrent playlist save or reload does not corrupt broadcast edits
- delete removes related broadcast-channel assignments correctly

### Playlists

- list, select, create, clone, and delete behavior correct
- active playlist behavior obvious and safe
- save and reload behavior is deterministic under concurrent edits elsewhere
- persistence reflected across app state
- upgrade and migration behavior is validated when older playlist files are in scope

### Icons

- icon list loads
- preview loads for built-in and custom icons
- upload works
- rename or replace works for custom icons
- set-default works
- delete restrictions for built-in or default icons are enforced
- icon file and model state stay consistent

### Audio Playback

Audio playback is embedded in NowPlaying and ChannelDetail rather than a standalone route, but it has its own transport layer and must be explicitly checked.

- "Listen" or play button correctly starts the audio stream for all active channels or a specific channel
- stream URL construction uses the correct `/api/v1/audio/stream/all` or `/api/v1/audio/stream/{channelUuid}` path
- silent keepalive behavior keeps the browser audio pipeline alive during quiet periods
- navigating away from the page that started the stream stops the stream cleanly — no orphaned HTTP stream
- multiple simultaneous audio streams from different tabs or sessions are handled without server-side resource leak
- audio stream reconnect behavior after network interruption is handled
- queue overflow and dropped-audio behavior is not visible to the user in a confusing way
- audio playback controls that reference a channel that has since stopped are handled gracefully

### Recordings

- list loads
- `/topic/recordings` STOMP subscription is wired so newly completed recordings appear without a manual refresh
- download works
- delete works
- decode or viewer flows work where supported
- media content types are correct

### Message Recording Viewer

- viewer route loads
- selected recording context is valid
- decode output renders correctly
- malformed files fail clearly

### RadioReference Integration

- auth state reflected correctly
- remote data load works
- error handling for unavailable upstream is clear
- batch import partial success and failure reporting are clear
- repeating an import makes duplicate-handling and idempotency behavior obvious
- import or selection flows preserve app consistency

### Settings

- section routing works
- preference edits persist
- settings reflect backend state
- destructive or high-impact settings are clear and safe
- changing settings with long-lived pages open does not leave stale UI state behind
- JMBE library install triggers a download and surfaces `/topic/jmbe/status` progress correctly; partial download, failure, and already-installed states are handled
- calibration flow starts, publishes progress via `/topic/calibration/status`, and surfaces completion or failure clearly; a second calibration attempt while one is in progress is handled

### Diagnostics

- runtime values plausible
- logs or metrics update correctly
- operational issues are visible here rather than hidden
- long-running subscription or transport leaks would be visible here if they occur

## End-to-End Flows That Must Be Exercised

A complete audit should include the following E2E scenarios.

### Authentication and Entry

1. Open a protected route while logged out.
2. Confirm redirect to login.
3. Log in.
4. Confirm redirect returns to the originally requested route.

### Dashboard to Monitoring

1. Open dashboard.
2. Verify summary values populate.
3. Navigate into monitoring.
4. Confirm live list and detail navigation work.

### Channel Creation to Operation

1. Create a new channel from the channel list.
2. Confirm redirect into channel detail or editor.
3. Save deeper channel edits.
4. Start the channel.
5. Confirm runtime state updates.
6. Stop the channel.
7. Refresh the browser and confirm saved configuration persists.

### Tuner to Spectrum Workflow

1. Open tuners.
2. Change enabled state.
3. Retune a tuner.
4. Open its spectrum page.
5. Confirm the selected tuner and spectrum data align.

### Alias Authoring Workflow

1. Open an alias list.
2. Create a new alias.
3. Add supported identifiers.
4. Save.
5. Reload and confirm the alias persists.
6. Edit metadata and supported identifiers.
7. Delete the alias.

### Broadcast Routing Workflow

1. Create a broadcast target of a specific type.
2. Fill the type-specific fields.
3. Assign alias lists.
4. Save.
5. Reload and confirm the configuration and alias routing persist.
6. Rename the broadcast.
7. Confirm broadcast-channel alias references migrate correctly.
8. Delete the broadcast.
9. Confirm broadcast-channel alias references are removed.

### Icon Management Workflow

1. Upload a custom icon.
2. Preview it.
3. Set it as default if needed.
4. Rename or replace it.
5. Reload and confirm the new icon state persists.
6. Delete it if it is not default.

### Audio Playback Workflow

1. Open NowPlaying or a Channel Detail page for an active channel.
2. Start audio playback.
3. Confirm audio stream starts and audio is heard or metered.
4. Navigate to a different route while audio is playing.
5. Confirm the stream stops cleanly — verify no orphaned request in browser dev tools.
6. Return and restart playback.
7. Simulate a brief network interruption if feasible and confirm reconnect or clear failure.

### Recording Workflow

1. Open recordings.
2. Download a recording.
3. Open or decode a message recording where supported.
4. Delete a recording.

### Playlist Workflow

1. Create or clone a playlist.
2. Select it as active.
3. Confirm related configuration surfaces reflect the active playlist state.
4. Reload and confirm the active selection persists where expected.

### Settings Workflow

1. Change a non-destructive setting.
2. Confirm the value persists.
3. Confirm affected surfaces reflect the change.

### Multi-Session and Concurrent Mutation Workflow

1. Open the same editable entity in two tabs or sessions.
2. Modify or delete it in one session while the other remains open.
3. Attempt to save or act from the stale session.
4. Confirm the outcome is deterministic and the UI makes the conflict explicit.

### Dirty Form Navigation Workflow

1. Open an editor and make unsaved changes.
2. Navigate away through the sidebar, browser back, deep link, or refresh.
3. Confirm the user is warned or the draft-preservation behavior is explicit.
4. Confirm there is no silent data loss or unintended save.

### Long-Running Session Workflow

1. Leave monitoring, dashboard, and at least one live transport surface open for an extended period.
2. Navigate between routes repeatedly.
3. Confirm subscription count, memory usage, and console noise do not grow unboundedly.
4. Confirm reconnect and cleanup behavior remain correct after idle time or temporary network loss.

### Bulk and Import Workflow

1. Trigger a batch or import path such as RadioReference import.
2. Confirm partial success and failure reporting are clear.
3. Retry the action and confirm duplicate handling or idempotency behavior is explicit.
4. Reload and confirm imported results persist correctly.

### Upgrade and Migration Workflow

1. Start with an older or pre-existing playlist and preference set when available.
2. Launch the current backend and frontend.
3. Confirm the console loads without fatal schema or compatibility errors.
4. Save a change, refresh, and restart if feasible.
5. Confirm migrated state remains valid and any version skew fails clearly rather than silently.

### Failure and Recovery Workflow

1. Trigger an API validation error.
2. Trigger a not-found or stale-selection scenario.
3. Trigger a network interruption or disconnect if feasible.
4. Confirm the UI fails clearly and recovers without leaving corrupt state.

## Audit Evidence Requirements

A proper audit should capture evidence, not only conclusions.

Required evidence types:

- source files reviewed
- commands run
- builds run
- tests run
- manual E2E scenarios executed
- screenshots or screen recordings where useful
- exact routes or actions used to reproduce issues
- actual API response payloads versus expected payload shapes when contract issues are involved
- STOMP frame captures, WebSocket close behavior, or stream traces for live-data issues
- security-response headers when origin-policy or browser-security behavior is in scope

## Finding Lifecycle

Findings discovered during an audit should follow a consistent workflow.

### Triage Decision

When a gap or defect is found, immediately decide:

- **Fix as you go** — the fix is small, low-risk, and self-contained. Fix it, verify it, and record it in the audit as "found and resolved" with the fix commit SHA. Do not defer fixable one-liners.
- **Record and defer** — the fix requires larger refactoring, a design decision, or cross-cutting changes that would expand the audit scope. Record the finding fully and defer the fix to a follow-up PR.
- **Record as known limitation** — the gap is intentional, out-of-scope for the current phase, or acceptable given the deployment model. Record it explicitly so it does not resurface as a surprise in the next audit.

### Fix-and-Verify Loop

For every finding that is fixed during the audit:

1. Confirm the fix is correct by re-exercising the exact reproduction path.
2. Confirm no regression was introduced: re-run the test suite (`./gradlew test` and `npx vitest`) and confirm the TypeScript build is clean (`npx tsc -p tsconfig.app.json --noEmit`).
3. In the audit report, change the finding status from **Open** to **Resolved** and record the commit SHA that contains the fix.
4. If the finding touched a service facade, persistence path, or live transport, confirm the fix survives a full cycle: browser refresh, app restart, or reconnect as appropriate.

### Keeping the Audit Report Current

- Update finding status in the report as fixes land, rather than waiting until the audit is complete.
- Do not leave a finding as **Open** if the fix has already been committed — a stale status misleads future readers.
- After all fixes are applied, re-run the minimum completion bar checklist before declaring the audit complete.

## Finding Format

Each finding in an audit should use a consistent structure.

### Finding Template

- Title
- Severity
- Security impact
- Category
- Area
- Affected route, transport, or backend domain
- Symptom
- User impact
- Workaround
- Reproduction steps
- Likely root cause
- Regression risk
- Recommended fix
- Evidence

### Severity Levels

- Security-Critical: auth bypass, authorization failure, injection, path traversal, unsafe origin exposure, or comparable security findings with realistic exploitation.
- Critical: data loss, destructive corruption, broken login or session handling, or system unusable for a core workflow.
- High: core workflow broken or misleading, but not catastrophic.
- Medium: workflow incomplete, inconsistent, fragile, or concurrency-prone.
- Low: polish, clarity, or secondary issue.

For security-related findings that do not rise to Security-Critical, keep the operational severity and set the Security impact field explicitly.

## Suggested Audit Output Template

The final written audit should usually follow this structure.

```md
# Audit Title

## Objective

## Scope

## Environment

## Version Baseline

## Method

## Inventory Covered

## Findings

## Surface Assessment

## Cross-Cutting Assessment

## E2E Results

## Risk Summary

## Recommended Actions

## Evidence
```

## Minimum Completion Bar For This Repo

An audit for the sdrtrunk web console should not be called complete unless it has done all of the following.

1. Reviewed the route inventory against the current app shell and route definitions.
2. Reviewed the live transport inventory against the current STOMP topics, stream paths, and frontend subscriptions.
3. Reviewed the matching backend controllers and service facades for the audited domains.
4. Checked mutation behavior through persistence and reload.
5. Verified at least one double-submit or idempotency scenario for a mutation-heavy surface.
6. Verified the auth redirect chain and recorded the current origin-policy and security-header posture.
7. Confirmed STOMP, WebSocket, or audio-stream cleanup on route change or disconnect.
8. Executed at least one concurrent mutation or multi-session scenario.
9. Exercised the key E2E paths for authentication, channels, tuners, aliases, broadcasts, icons, recordings, and one bulk or import path.
10. Reported findings with severity, category, impact, workaround, regression risk, and evidence.
11. Distinguished implemented defects from roadmap gaps.
12. Verified feature wiring completeness: every planned route resolves, every planned STOMP topic has a subscriber or is explicitly recorded as dark, every API client method is backed by an existing endpoint, and any dead UI, orphaned endpoint, skipped topic, or auth-model drift is called out as a finding.

## Notes For Future Audits

- Record the repository commit SHA being audited and the commit SHA or tag at which each companion doc below was consulted. Do not treat a moving branch head as a canonical baseline.
- Use [DESKTOP_GUI_DISSECTION.md](DESKTOP_GUI_DISSECTION.md) when auditing desktop-to-web conceptual parity.
- Use [DESKTOP_WEB_FRONTEND_COMPARISON.md](DESKTOP_WEB_FRONTEND_COMPARISON.md) when auditing whether web surfaces preserve the right mental model.
- Use [WEB_PLATFORM_PLAN.md](WEB_PLATFORM_PLAN.md) as the expected-scope reference for unfinished or planned web capabilities.