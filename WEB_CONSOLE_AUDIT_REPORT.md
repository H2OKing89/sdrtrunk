> **ARCHIVED — 2026-04-06 (pass 3 final)**  
> This document covers the audit cycle that ran from 2025-07-16 through 2026-04-06.  
> 22 of 24 findings are resolved. Two items carry forward:  
> — **F-11** (Low) TypeScript generated-client migration incomplete  
> — **F-17** (Info) Phase 7 planned work (not a defect)  
> Current audit work is in **WEB_CONSOLE_AUDIT_REPORT_2.md**.

---

# sdrtrunk Web Console — Audit Report (Archived)

**Branch:** `feat/web-console`  
**Audit Date:** 2025-07-16  
**Status Refresh:** 2026-04-06 (pass 1 — hook extraction, client migration, F-15/F-16 resolution)  
**Status Refresh:** 2026-04-06 (pass 2 — F-20 through F-24 added; AudioControllerTest/EventControllerTest/service-test inventory update; sign-out cookie gap, RecordingList audio 401, EventTable parse-guard, decode upload-size cap, JMBE blocking GitHub call)  
**Status Refresh:** 2026-04-06 (pass 3 — F-20 through F-24 resolved: authStore logout now calls authApi.logout(); RecordingList audio uses authenticated blob-URL via Axios; EventTable STOMP handler normalises single-object payloads; RecordingController decode adds 50 MiB size cap; JmbeService.getLatestRelease adds 15-min TTL cache)  
**Auditor:** GitHub Copilot (source review)  
**Canonical Reference:** `WEB_PLATFORM_PLAN.md`  

---

## 1. Objective

This audit covers the full sdrtrunk web console implementation — browser layer, REST API, service facades, live transport, security, and persistence — against `WEB_PLATFORM_PLAN.md` as the binding specification.

**Questions the audit is expected to answer:**

1. Which plan features are implemented correctly, partially, or absent?
2. Are there security vulnerabilities that must be resolved before beta or production deployment?
3. Are there data-loss or reliability risks an operator would encounter in normal use?
4. Is the live transport (STOMP, binary WebSocket, chunked audio) wired correctly end-to-end?
5. What is the release risk rating, and what actions are required to reduce it?

**Audit type:** combined correctness + release-readiness + security.

Phases 1–6 plus the shipped Phase 7 security foundation (JWT auth, refresh-cookie flow, CSP) and the baseline Playwright E2E harness are treated as the "implemented" target. Remaining Phase 7 work (reverse-proxy base-path, broader E2E coverage, theme, notifications, shortcuts) is in-scope for gap recording but out-of-scope for non-completion findings.

---

## 2. Scope

### In-Scope

| Layer | Coverage |
|---|---|
| Frontend routes | All 23 routes registered in `App.tsx` |
| REST controllers | All 19 controllers in `web/controller/` |
| Service facades | All 18 facades in `web/service/` |
| Bridge services | All 6 services in `web/bridge/` |
| Security | `JwtSecurityConfig`, `MutationRateLimiter`, JWT token lifecycle, CSP |
| Live transport | STOMP (`/ws/stomp`), binary WS (`/ws/spectrum`), chunked HTTP audio |
| Exception handling | `GlobalExceptionHandler`, `FxThreadHelper` timeout surface |
| Persistence | Playlist XML, preferences serialization, in-memory browser auth state |
| Test infrastructure | All tests in `src/test/java/io/github/dsheirer/web/` |

### Out-of-Scope

- Native SDR hardware drivers (`source/tuner/`)
- DSP pipeline (`dsp/`)
- Protocol decoders (`module/decode/`)
- Audio codecs and JMBE native library internals (`audio/`)
- Desktop Swing/JavaFX GUI
- Remaining Phase 7 items beyond the shipped auth/CSP foundation and baseline Playwright coverage (reverse-proxy base-path, keyboard shortcuts, theme, browser notifications, broader responsive polish)

### Environment

**Source review plus focused runtime validation.** Findings combine static analysis of source files with targeted verification against a live embedded server. Validation included focused Gradle controller tests, regenerated OpenAPI/TypeScript client inspection, frontend production builds, targeted lint on touched frontend files, and Playwright auth/diagnostics browser flows against `http://127.0.0.1:18080`. No multi-session, reverse-proxy, or long-running soak validation was performed.

### Canonical Documents

- `WEB_PLATFORM_PLAN.md` — master feature and API contract reference
- `WEB_CONSOLE_AUDIT_PLAYBOOK.md` — audit structure requirement
- `dto-mapping.instructions.md`, `web-platform.instructions.md`, `testing.instructions.md`

---

## 3. System Inventory

### 3.1 Frontend Route Inventory

| Route | Component | Status vs. Plan |
|---|---|---|
| `/` | redirect → `/dashboard` | ✅ Present |
| `/dashboard` | `Dashboard` | ✅ Present |
| `/monitoring` | `NowPlaying` | ✅ Present |
| `/monitoring/events` | `EventTable` | ✅ Present |
| `/channels` | `ChannelList` | ✅ Present |
| `/channels/:id` | `ChannelDetail` | ✅ Present |
| `/tuners` | `TunerList` | ✅ Present |
| `/map` | `MapView` | ✅ Present |
| `/aliases` | `AliasList` | ✅ Present |
| `/aliases/:listName` | `AliasList` | ✅ Present |
| `/channel-maps` | `ChannelMaps` | ✅ Present |
| `/broadcasts` | `Broadcasts` | ✅ Present |
| `/playlists` | `PlaylistManager` | ✅ Present |
| `/icons` | `IconManager` | ✅ Present |
| `/integrations/radioreference` | `RadioReference` | ✅ Present |
| `/settings` | `Settings` | ✅ Present |
| `/settings/:section` | `Settings` | ✅ Present |
| `/spectrum` | `SpectrumView` | ✅ Present |
| `/spectrum/:tunerId` | `SpectrumView` | ✅ Present |
| `/diagnostics` | `Diagnostics` | ✅ Present |
| `/recordings` | `RecordingList` | ✅ Present |
| `/recordings/viewer` | `MessageRecordingViewer` | ✅ Present |
| `/login` | `Login` | ✅ Present |

**All routes lazy-loaded** via `React.lazy` + `Suspense`, and the route tree includes a catch-all `*` → `NotFound` fallback.

### 3.2 Backend Controller Inventory

| Controller | Path Prefix | Rate-Limited | Status vs. Plan |
|---|---|---|---|
| `AliasController` | `/api/v1/aliases` | ✅ Yes | ✅ Present |
| `AudioController` | `/api/v1/audio` | N/A (reads only) | ✅ Present |
| `BroadcastController` | `/api/v1/broadcasts` | ✅ Yes | ✅ Present |
| `CalibrationController` | `/api/v1/calibration` | ✅ Yes | ✅ Present |
| `ChannelController` | `/api/v1/channels` | ✅ Yes | ✅ Present |
| `ChannelMapController` | `/api/v1/channel-maps` | ✅ Yes | ✅ Present |
| `DiagnosticsController` | `/api/v1/diagnostics` | N/A (reads + report gen) | ✅ Present |
| `IconController` | `/api/v1/icons` | ✅ Yes | ✅ Present |
| `IntegrationController` | `/api/v1/integrations` | ✅ Yes | ✅ Present |
| `JmbeController` | `/api/v1/jmbe` | ✅ Yes | ✅ Present |
| `MapController` | `/api/v1/map` | ✅ Yes (view persist) | ✅ Present |
| `PlaylistController` | `/api/v1/playlists` | ✅ Yes | ✅ Present |
| `PreferenceController` | `/api/v1/preferences` | ✅ Yes | ✅ Present |
| `RecordingController` | `/api/v1/recordings` | N/A (reads + decode) | ✅ Present |
| `SpectrumController` | `/api/v1/spectrum` | N/A (reads only) | ✅ Present |
| `SystemController` | `/api/v1/system` | Partial | ✅ Present |
| `TunerController` | `/api/v1/tuners` | ✅ Yes | ✅ Present |
| `EventController` | `/api/v1/events` | N/A (reads only) | ✅ Present |

### 3.3 Service Facade Inventory

All 18 service facades in `web/service/` are present. `EventService` now provides the retained global decode-event history behind `GET /api/v1/events`. `MessageRecordingService` remains present as an extension not in the original plan table.

### 3.4 Bridge Service Inventory

| Service | STOMP/WS Output | Notes |
|---|---|---|
| `WebEventBridgeService` | `/topic/channels/state`, `/topic/events`, `/topic/events/{channelUuid}`, `/topic/calls`, `/topic/tuners/state`, `/topic/system/status`, `/topic/streams`, `/topic/recordings` | Publishes new completed recordings as `RecordingDTO` |
| `WebMapBridgeService` | `/topic/map/entities` | ✅ |
| `WebSignalBridgeService` | `/topic/channels/signal` | ✅ |
| `WebAudioService` | Binary WS (audio) via AudioController | Bounded queues (512 incoming, 200/consumer), 5 s keepalive, 30 s orphan audit |
| `WebSpectralService` | `/ws/spectrum?tunerId={id}` | Reference-counted per tuner |
| `WebLogBuffer` | REST-only buffer for `DiagnosticsController` | ✅ |

**Published by controller directly (not bridge):**
- `/topic/jmbe/status` — published inside `JmbeController` during install flow

### 3.5 Live Transport Summary

| Transport | Path | Frame / Protocol | Auth | Backpressure |
|---|---|---|---|---|
| STOMP / SockJS | `/ws/stomp` | JSON over STOMP 1.2 | Endpoint `permitAll`; client sends Bearer when authenticated | None — STOMP is fire-and-forget |
| Spectrum binary WS | `/ws/spectrum?tunerId=` | int64 centerFreq, float32 sampleRate, uint16 binCount, float32[] bins | Endpoint `permitAll` | Reference-counted sessions |
| Chunked audio | `/api/v1/audio/stream/{channelUuid}` | MP3 chunks (chunked transfer) | Bearer access token or short-lived query token | 200-chunk bounded queue per consumer |
| Chunked audio (mix) | `/api/v1/audio/stream/all` | MP3 chunks | Bearer access token or short-lived query token | Same as above |

**Spectrum frame layout** confirmed to match `WEB_PLATFORM_PLAN.md` §Binary WebSocket. Frontend decodes `int64` center frequency via `BigInt`, correct for JavaScript.

**STOMP heartbeat is now configured** at 10-second intervals on both client and server. `stompStore.ts` advertises `heartbeatIncoming`/`heartbeatOutgoing`, and `WebSocketConfiguration` applies the same interval to the SockJS endpoint and simple broker via a dedicated scheduler.

### 3.6 Persistence Touchpoints

| Touchpoint | Location | Format | Upgrade Risk |
|---|---|---|---|
| Playlist + aliases + channels | `$SDRTRUNK_HOME/playlist.xml` | Jackson XML | Schema changes require migration |
| Global preferences | `$SDRTRUNK_HOME/sdrtrunk_preferences.xml` | Jackson XML | Same |
| Web server password | Inside preferences XML | bcrypt hash | Password must be reset if hash algo changes |
| Icon files | `$SDRTRUNK_HOME/icons/` | PNG/image files | None |
| Access token (browser) | `authStore.ts` module memory | JWT bearer token | Lost on full page reload |
| Refresh token | `refresh` cookie | JWT refresh token | `httpOnly`, `SameSite=Strict`, rotated on refresh |

---

## 4. Audit Method

The audit combined source analysis with focused runtime validation. The following methods were applied across all in-scope artefacts:

1. **Full file reads** — all 19 controllers, all 6 bridge services, all key service facades (`AliasService`, `ChannelService`, `EventService`, `WebEventBridgeService`, `WebAudioService`, `WebSpectralService`), all 20 frontend page components, all 4 hooks, all 4 Zustand stores, all of `api/client.ts` (~850 lines).

2. **Plan-vs-implementation comparison** — every route, controller, STOMP topic, binary WS path, DTO shape, and API contract in `WEB_PLATFORM_PLAN.md` was cross-referenced against the actual implementation.

3. **Security static analysis** — `JwtSecurityConfig`, `MutationRateLimiter`, `WebConfiguration.addCorsMappings`, `BinaryWebSocketConfiguration`, `GlobalExceptionHandler`, `authStore.ts` (in-memory token handling), `/ws/**` permitAll posture, CSP policy, open-redirect guard in `routing.ts`.

4. **Thread-model analysis** — `FxThreadHelper.runOnFxThread()` timeout behavior, `GlobalExceptionHandler` exception-to-status mapping, bridge service `Platform.runLater()` dispatch patterns.

5. **Test coverage inventory** — all test files in `src/test/java/io/github/dsheirer/web/controller/` enumerated; gaps against controller inventory documented.

6. **OpenAPI and generated-client review** — `web/specs/openapi.json`, `npm run generate-api`, checked-in `web/src/api/generated/`, and the compatibility wrapper in `web/src/api/client.ts` were compared against backend controllers and refreshed where needed.

7. **Focused runtime validation** — targeted Gradle tests (`AuthControllerTest`, `DiagnosticsControllerTest`, `MutationRateLimitedControllerTest`), `npm run build`, targeted ESLint on touched frontend files, and Playwright auth/diagnostics flows against the live embedded app were executed after the backend/frontend changes landed. A subsequent live-server probe against `http://localhost:18081` (RTL-SDR hardware active, P25 channel decoding) confirmed auth, tuner, channel, events, logs, query-token, and diagnostics-download endpoints all returning correct shapes and status codes. The probe also discovered F-18 (`heapUsedMb: 0` / `heapTotalMb: 0` in `/system/status` and `/system/resources`) and F-19 (CSP `media-src` missing, blocking audio player `blob:` URLs), both of which were fixed and verified in the same session.

**Evidence not collected (limitations):**
- No reverse-proxy or base-path deployment validation
- No long-running session or multi-tab concurrency testing
- No load or distributed rate-limit stress testing
- No comprehensive live browser coverage beyond the new auth/diagnostics baseline flows

---

## 5. Findings

Findings are ordered by severity (Critical → High → Medium → Low → Info).

---

### F-01 — React ErrorBoundary Coverage Was Missing
**Severity:** Resolved (was Critical)  
**Category:** Bug / Design gap  
**Regression risk:** Low  
**Security dimension:** No

**Status refresh:** Resolved in current codebase.

**Current state:** `components/common/ErrorBoundary.tsx` now exists and `App.tsx` wraps both the authenticated and unauthenticated route trees with it. The authenticated boundary uses `resetKeys={[pathname]}` so navigating to a different route clears captured error state automatically.

**Impact:** Unhandled render errors now fall back to recovery UI instead of blank-screening the entire application.

**Residual risk:** The boundary is app-wide rather than per-route, so a crashing route still replaces the shell until the user retries or navigates away.

---

### F-02 — Dirty-Form Protection Was Partial
**Severity:** Resolved (was Critical)  
**Category:** Design gap / Data-loss risk  
**Regression risk:** Low  
**Security dimension:** No

**Status refresh:** Resolved in current codebase.

**Current state:** The original "no `useBlocker` anywhere" finding is stale. Dirty guards now exist in `ChannelDetail`, `AliasList`, `Broadcasts`, `ChannelMaps`, `TunerList` advanced controls, and the full `Settings` route. Settings now uses the shared `useDirtyGuard` hook at the route level with per-section dirty tracking across application, web, directories, display, calls, recording, mp3, tuners, audio, talkgroups, and JMBE settings.

**Impact:** The audited save-capable editor surfaces now warn before route changes or browser reloads would discard unsaved edits.

**Evidence:** The dirty-form implementation now follows a consistent pattern across the previously missing settings surface rather than leaving it as the last major gap.

**Residual risk:** Frontend regression coverage is still absent for these navigation guards.

---

### F-03 — `ChannelController` Mutations Lacked Rate Limiting
**Severity:** Resolved (was High)  
**Category:** Security gap  
**Regression risk:** Low  
**Security dimension:** Yes

**Status refresh:** Resolved in current codebase.

**Current state:** `ChannelController` now injects `MutationRateLimiter` and gates create, update, delete, start, and stop mutations.

**Impact:** Per-IP throttling now protects the JavaFX-thread mutation path from simple flood traffic.

**Evidence:** `ChannelControllerTest` covers 429 responses for rate-limited mutations and a representative allowed-path success case.

---

### F-04 — `BroadcastController` Mutations Lacked Rate Limiting
**Severity:** Resolved (was High)  
**Category:** Security gap  
**Regression risk:** Low  
**Security dimension:** Yes

**Status refresh:** Resolved in current codebase.

**Current state:** `BroadcastController` now injects `MutationRateLimiter` and rate-limits broadcast CRUD plus alias-list assignment changes.

**Impact:** Broadcast mutation traffic now shares the same per-IP backpressure as the other mutation-heavy controllers.

**Evidence:** `BroadcastControllerTest` covers 429 responses for rate-limited mutations and representative allowed-path success cases.

---

### F-05 — Browser Credentials Were Stored in `sessionStorage`
**Severity:** Resolved (was High)  
**Category:** Security issue  
**Regression risk:** Low  
**Security dimension:** Yes

**Status refresh:** Resolved in current codebase.

**Current state:** The frontend now uses JWT auth. `authStore.ts` keeps the access token in module memory only, `AuthController` rotates a `httpOnly; SameSite=Strict` refresh cookie, and active source under `web/src` no longer persists credentials or tokens to `sessionStorage` or `localStorage`.

**Impact:** Browser Web Storage is no longer an auth secret store, which materially reduces XSS credential-exfiltration risk.

**Residual risk:** `/ws/**` remains intentionally `permitAll` on the server in the LAN deployment model, so WebSocket subscription auth is still a separate hardening question.

---

### F-06 — Content-Security-Policy Headers Were Absent
**Severity:** Resolved (was High)  
**Category:** Security gap  
**Regression risk:** Low  
**Security dimension:** Yes

**Status refresh:** Resolved in current codebase.

**Current state:** `JwtSecurityConfig` applies `Content-Security-Policy` in both the auth-enabled and auth-disabled filter chains. The current policy restricts scripts to same-origin, blocks plugin objects and framing, allows same-origin REST/WebSocket traffic, and explicitly allows the OpenStreetMap tile hosts used by `MapView`.

**Impact:** The browser now enforces a meaningful baseline against script injection and framing attacks without breaking map tiles.

**Evidence:** `JwtSecurityConfigTest` covers both the configured directives and header emission.

---

### F-07 — `/topic/recordings` STOMP Topic Was Dark
**Severity:** Resolved (was Medium)  
**Category:** Feature gap / Design gap  
**Regression risk:** Low  
**Security dimension:** No

**Status refresh:** Resolved in current codebase.

**Current state:** `WebEventBridgeService` now snapshots the recordings directory and publishes new `RecordingDTO` entries to `/topic/recordings`. `RecordingList.tsx` subscribes to that topic and merges new recordings into the TanStack Query cache while retaining its 15-second poll as a reconciliation fallback.

**Impact:** Newly completed recordings can appear in the library immediately instead of waiting for the next poll interval.

**Evidence:** `WebEventBridgeServiceTest` now covers the `/topic/recordings` publication path.

**Residual risk:** Out-of-band deletions or renames still depend on the existing periodic poll for eventual reconciliation.

---

### F-08 — `EventController` and `EventTable` Not Built
**Severity:** Resolved (was Medium)  
**Category:** Feature gap  
**Regression risk:** Low  
**Security dimension:** No

**Status refresh:** Resolved in current codebase.

**Current state:** `EventController` now serves `GET /api/v1/events` with `channel`, `protocol`, `type`, and `since` filters via `EventService`, which aggregates retained decode-event history from active processing chains. The frontend now registers `/monitoring/events`, renders `EventTable`, seeds from the retained REST snapshot, and merges live `/topic/events` batches into the TanStack Query cache.

**Impact:** Operators now have a dedicated global monitoring history surface instead of relying on per-channel event views only.

**Evidence:** `EventControllerTest` and `EventServiceTest` cover the new endpoint/filtering path, and the frontend build now includes the dedicated `EventTable` chunk.

---

### F-09 — `GET /system/resources` Endpoint Missing
**Severity:** Resolved (was Medium)  
**Category:** Feature gap / Contract gap  
**Regression risk:** Low  
**Security dimension:** No

**Status refresh:** Resolved in current codebase.

**Current state:** The original finding was partly stale: `SystemController` and `SystemService` already implemented `GET /api/v1/system/resources`. The remaining gap was the frontend contract. `client.ts` now exposes `systemApi.getResources()`, and `Diagnostics.tsx` now polls `/system/resources` for CPU, heap, and thread metrics while continuing to use `/system/status` for uptime and active-count data.

**Impact:** The dedicated resource snapshot contract is now available to the web UI and external consumers without overloading the broader status endpoint.

---

### F-10 — No STOMP Heartbeat Configured
**Severity:** Resolved (was Medium)  
**Category:** Operational / Reliability risk  
**Regression risk:** Low  
**Security dimension:** No

**Status refresh:** Resolved in current codebase.

**Current state:** `stompStore.ts` now sets `heartbeatIncoming: 10_000` and `heartbeatOutgoing: 10_000`, and `WebSocketConfiguration` now advertises the same interval on both the SockJS endpoint and the Spring simple broker using a dedicated heartbeat scheduler.

**Impact:** Idle STOMP sessions now emit negotiated heartbeats often enough to survive common reverse-proxy idle timeouts without depending solely on reconnect after silent disconnect.

**Residual risk:** Reconnect behavior after real proxy interruption is still only statically reviewed; no live reverse-proxy session test was performed.

---

### F-11 — TypeScript API Client Migration Is Incomplete
**Severity:** Low (was Medium)  
**Category:** Structural / Drift risk  
**Regression risk:** Low  
**Security dimension:** No

**Problem:** `WEB_PLATFORM_PLAN.md` specifies the generated TypeScript client as the canonical API surface. That workflow is now active: `npm run generate-api` was used to refresh the checked-in SDK under `web/src/api/generated/`, and `web/src/api/client.ts` now routes auth, system, diagnostics, calibration, JMBE, and events calls through generated operations. However, a number of domains remain as hand-maintained compatibility wrappers.

**Progress:** `jmbeApi` (all 4 operations: `getStatus`, `getLatestRelease`, `startDownload`, `setPath`) and `eventsApi` (1 operation: `getAll`) migrated to generated operations in this update. Remaining hand-wrapped domains: `channelsApi`, `tunersApi`, `channelMapsApi`, `aliasesApi`, `broadcastsApi`, `playlistsApi`, `iconsApi`, `preferencesApi`, `radioReferenceApi`, `audioApi`, `recordingsApi`, `mapApi`, `spectrumApi`.

**Impact:** Drift risk continues to reduce as more domains migrate. The residual risk is that unmigrated wrappers can still diverge silently from controllers or the generated spec if future backend changes are not followed by regeneration and wrapper cleanup.

**Recommendation:** Continue migrating the remaining domains to generated operations incrementally. Treat `npm run generate-api` as mandatory whenever backend API or DTO shapes change.

---

### F-12 — Calibration Status Path Drift Was Documentation-Only
**Severity:** Resolved (was Low)  
**Category:** Documentation / Contract sync  
**Regression risk:** Low  
**Security dimension:** No

**Status refresh:** Resolved in current codebase.

**Current state:** `CalibrationController`, the generated client, the frontend wrapper, and `WEB_PLATFORM_PLAN.md` now agree on `GET /api/v1/calibration/status` as the canonical status endpoint.

**Impact:** Removes one of the concrete plan-vs-client drift signals that originally justified this finding and makes the generated client reliable for this surface.

**Residual risk:** As long as some APIs remain hand-wrapped in `client.ts`, future path changes still need explicit regeneration and review.

---

### F-13 — Diagnostics Report Downloads Now Expose Canonical GET Routes
**Severity:** Resolved (was Low)  
**Category:** Contract gap / REST convention  
**Regression risk:** Low  
**Security dimension:** No

**Status refresh:** Resolved in current codebase.

**Current state:** `DiagnosticsController` now exposes canonical `GET /api/v1/diagnostics/reports/processing` and `GET /api/v1/diagnostics/reports/thread-dump` routes, preserves the prior POST variants as compatibility aliases, and the frontend/generated client now use the GET form.

**Impact:** Restores REST-consistent download semantics without breaking older POST-based callers. Focused Playwright validation confirmed that the processing-report download returns an attachment response from the GET route.

**Residual risk:** None beyond the normal need to regenerate the checked-in client when diagnostics contract changes.

---

### F-14 — `FxThreadHelper` Timeout Surfaces as Untyped 500
**Severity:** Resolved (was Low)  
**Category:** Reliability / Error contract  
**Regression risk:** Low  
**Security dimension:** No

**Status refresh:** Resolved in current codebase.

**Current state:** `FxThreadHelper.runOnFxThread()` now throws `FxThreadTimeoutException` on FX-thread timeout, and `GlobalExceptionHandler` maps that exception to `503 Service Unavailable` with `urn:sdrtrunk:error:fx-timeout`. `GlobalExceptionHandlerTest` covers the new ProblemDetail contract.

**Impact:** Clients can now distinguish retryable FX-thread saturation from a generic internal server error and apply more appropriate retry or backoff behavior.

**Residual risk:** Interrupted waits still fall through the generic internal-error path, so the dedicated 503 contract only applies to true FX-thread timeout overloads.

---

### F-15 — `GET /jmbe/releases/latest` Is Undocumented
**Severity:** Resolved (was Info)  
**Category:** Documentation gap  
**Regression risk:** None  
**Security dimension:** No

**Status refresh:** Resolved in current codebase.

**Current state:** `JmbeController.getLatestRelease()` carries `@Operation(summary = "Fetch the latest JMBE release metadata from GitHub")` and the endpoint appears in both `web/specs/openapi.json` and the regenerated SDK (`getLatestRelease` in `sdk.gen.ts`). The `jmbeApi.getLatestRelease()` wrapper in `client.ts` now calls the generated operation rather than `apiClient.get` directly, completing the migration of the JMBE domain.

---

### F-16 — Plan-Specified Hook Files Not Present
**Severity:** Resolved (was Info)  
**Category:** Refactor gap  
**Regression risk:** None  
**Security dimension:** No

**Status refresh:** Resolved in current codebase.

**Current state:** All four plan-specified hooks now exist in `web/src/hooks/`:

| Hook | File | Replaces |
|---|---|---|
| `useChannelState` | `useChannelState.ts` | Inline `useStompSubscription` + `useState` + seeding `useEffect` in `Dashboard` and `NowPlaying` |
| `useSystemStatus` | `useSystemStatus.ts` | Inline `useStompSubscription` + `useState` + seed `useEffect` in `Dashboard` |
| `useLiveEvents` | `useLiveEvents.ts` | Inline `useStompSubscription` + `useState` for `/topic/events` in `Dashboard` and `NowPlaying` |
| `useSpectralData` | `useSpectrumStream.ts` | Already extracted (pre-existing) |

`Dashboard.tsx` and `NowPlaying.tsx` now import and use the three new hooks. The duplicated STOMP subscription blocks, seeding `useEffect` calls, and related `useState` declarations have been removed. TypeScript compiles cleanly after the refactor.

**Residual:** `ChannelDetail.tsx` inlines its own `/topic/events/{uuid}` subscription (single-event variant with REST-history seeding and deduplication logic) — this is distinct enough from the global-events hook to justify keeping it inlined.

---

### F-20 — Sign Out Does Not Revoke the Server-Side Refresh Cookie
**Severity:** Medium  
**Category:** Security / Auth gap  
**Regression risk:** Low  
**Security dimension:** Yes

**Problem:** `useAuthStore.logout()` in `authStore.ts` clears client-side state (access token, timers, authenticated flag) but never calls `authApi.logout()`. As a result, `POST /api/v1/auth/logout` is never invoked when the user clicks Sign Out via `AppShell.tsx`. The `httpOnly; SameSite=Strict` refresh cookie on the server is never revoked and remains valid until the server-side 7-day expiry. Any process that holds the refresh cookie can still obtain fresh access tokens after the user has signed out in the browser.

**Evidence:** `AppShell.tsx` L132 calls only `const logout = useAuthStore(s => s.logout)`. `authStore.ts` L100–105 `logout()` method clears local state without an `authApi.logout()` call. `client.ts` L91 confirms `authApi.logout()` exists (`generatedLogout`) and calls `POST /api/v1/auth/logout`.

**Fix:** Add `await authApi.logout().catch(() => {})` at the start of `authStore.logout()` before clearing local state. The `.catch` suppresses network failures so a logout always completes locally even if the server is unreachable.

**Status:** Resolved. `authStore.ts` `logout()` now fires `void authApi.logout().catch(() => {})` before clearing local state.

---

### F-21 — `RecordingList` Audio Player Sends No Auth Token
**Severity:** Medium  
**Category:** Bug / Functional regression  
**Regression risk:** None (additive fix required)  
**Security dimension:** No

**Problem:** `RecordingList.tsx` L116–131 plays recordings using a native `<audio>` element with `src={recordingsApi.downloadUrl(playingFile)}`. `recordingsApi.downloadUrl` returns a plain URL string. The browser makes the HTTP request for that URL without any `Authorization` header. When auth is enabled, the server returns HTTP 401, the `onError` handler fires, `playingFile` is cleared, and the user sees `"Failed to load audio playback for …"` with no explanation that auth is the cause.

The **Download** button works correctly because it uses Axios via `recordingsApi.download()` which injects the Bearer token via the Axios interceptor.

**Fix:** Use the same query-token pattern that `useAudioStream.ts` already implements for non-MediaSource audio: before setting `src`, call `authApi.queryToken()` to obtain a short-lived token, then append it as a `?token=` query parameter. Alternatively, fetch the blob via Axios and create a `blob:` URL, cleaning up with `URL.revokeObjectURL` on unmount.

**Status:** Resolved. `RecordingList.tsx` now fetches audio via `apiClient.get<Blob>` (with Bearer token) inside a `useEffect`, creates an authenticated `blob:` URL, and revokes it on cleanup. A "Loading…" placeholder is shown until the blob is ready.

---

### F-22 — `EventTable` STOMP Handler Lacks Array-vs-Object Guard
**Severity:** Low  
**Category:** Robustness gap  
**Regression risk:** None  
**Security dimension:** No

**Problem:** `EventTable.tsx` STOMP subscription handler for `/topic/events` casts directly to `DecodeEventDTO[]` without checking whether the parsed value is an array:

```ts
const batch: DecodeEventDTO[] = JSON.parse(msg.body)
queryClient.setQueryData(..., existing => mergeDecodeEventBatch(existing, batch, ...))
```

`useLiveEvents.ts` handles the same topic defensively: it normalises a single-object payload to `[payload]` before merging, and filters each element through `isDecodeEventDTO`. If the server emits a single object instead of an array on this topic, `EventTable` will spread a non-array into `mergeDecodeEventBatch` and throw a runtime `TypeError`.

**Fix:** Apply the same normalisation as `useLiveEvents`:
```ts
const parsed: unknown = JSON.parse(msg.body)
const batch = Array.isArray(parsed) ? parsed as DecodeEventDTO[] : [parsed as DecodeEventDTO]
```

**Status:** Resolved. `EventTable.tsx` STOMP handler now parses into `unknown`, then wraps a non-array in `[parsed]` before passing to `mergeDecodeEventBatch`.

---

### F-23 — `POST /recordings/decode` Has No Explicit Upload Size Cap
**Severity:** Low  
**Category:** Resource / Operational risk  
**Regression risk:** None  
**Security dimension:** Yes (denial of service)

**Problem:** `RecordingController.decode()` accepts a multipart `.bits` file without an explicit byte-range check. `IconController` sets `MAX_ICON_UPLOAD_BYTES = 1_048_576L` and enforces it before invoking the service. The decode endpoint has no equivalent guard. An authenticated operator can upload an arbitrarily large `.bits` file; the temporary file, memory allocation during decode, and resulting JSON array are all unbounded.

**Fix:** Add a `MAX_DECODE_UPLOAD_BYTES` constant (e.g. 50 MiB) and check `file.getSize()` before calling the service, returning `400` if exceeded. This mirrors the existing `IconController` pattern.

**Status:** Resolved. `RecordingController` now declares `MAX_DECODE_UPLOAD_BYTES = 50L * 1024 * 1024` and returns HTTP 413 (Payload Too Large) before `transferTo()` if the upload exceeds the cap.

---

### F-24 — `JmbeController.getLatestRelease()` Blocks the Request Thread on Outbound GitHub HTTP
**Severity:** Info / Operational risk  
**Category:** Reliability / Latency risk  
**Regression risk:** None  
**Security dimension:** No

**Problem:** `GET /api/v1/jmbe` status endpoint triggers a synchronous outbound HTTP call to GitHub Releases to resolve `latestVersion`. This call happens on the request thread. If GitHub is slow, rate-limiting, or unreachable (common in LAN-isolated deployments), the thread blocks for the full HTTP timeout. Under concurrent Settings page loads, this can exhaust the embedded Tomcat thread pool.

**Fix options:** (a) Cache the result with a short TTL (e.g. 15 minutes) — subsequent calls within the window return the cached value; (b) make the GitHub fetch async and return `"latestVersion": null` immediately if no cached value is available; (c) limit the blocking call to the dedicated `GET /api/v1/jmbe/releases/latest` endpoint and omit `latestVersion` from the general status response.

**Status:** Resolved. `JmbeService.getLatestRelease()` now caches the last GitHub response in `volatile Release mCachedRelease` with a 15-minute TTL (`RELEASE_CACHE_TTL_MS`). Requests within the window return the cached value without a blocking outbound call.

---

### F-17 — Phase 7 Is Partially Implemented
**Severity:** Info (Planned future work)  
**Category:** Planned / Not yet due  
**Regression risk:** None  
**Security dimension:** Partial (JWT)

**Items not yet started:**
- Reverse-proxy base-path support (`server.servlet.context-path` configuration)
- Browser notifications API integration
- Keyboard shortcut registry
- Theme toggle (dark/light)
- Full responsive design pass (mobile/tablet breakpoints)
- Broader E2E coverage across the remaining P0 flows

**Already implemented from the Phase 7 security scope and readiness baseline:**
- JWT auth (`AuthController`, access tokens, refresh-cookie flow, in-memory access token storage)
- CSP via `JwtSecurityConfig`
- Baseline Playwright coverage for login redirect/resume, dashboard load, diagnostics render, and processing-report download

None of the remaining items are regressions — they are still future work rather than missing foundational security controls.

---

### F-18 — `heapUsedMb` / `heapTotalMb` Always Zero in Headless / Web-Only Mode
**Severity:** Medium (incorrect UI metrics, no security or data-loss risk)  
**Category:** Bug (runtime behaviour diverges from spec)  
**Regression risk:** None (additive fix)  
**Security dimension:** None

**Problem:** `SystemService.getStatus()` and `SystemService.getResources()` read heap values from `ResourceMonitor.memoryUsedProperty()` and `ResourceMonitor.memoryAllocatedProperty()` — JavaFX `LongProperty` fields whose values are populated only inside a `Platform.runLater()` callback scheduled by a background timer. When the sdrtrunk server is run in headless mode or without an active JavaFX application thread, those callbacks are never processed and both properties remain at their initialised value of `0`. Confirmed against a live server: `GET /api/v1/system/status` and `GET /api/v1/system/resources` returned `{"heapUsedMb": 0, "heapTotalMb": 0}` despite the JVM consuming several hundred MB.

The same indirection applied to `cpuPercent`, which also came from a JavaFX `DoubleProperty` updated only via `Platform.runLater()`.

**Fix:** `SystemService` now reads heap and CPU metrics directly from JVM APIs instead of through the JavaFX property chain:
- `Runtime.getRuntime().totalMemory()` → heap total
- `Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()` → heap used
- `ManagementFactory.getOperatingSystemMXBean().getSystemLoadAverage() / Runtime.getRuntime().availableProcessors()` → CPU load (same formula as `ResourceMonitor`, without FX-thread dependency)

The `ResourceMonitor` dependency was removed from `SystemService` entirely since it was no longer needed.

**Evidence:** Source change in `SystemService.java`; `ResourceMonitor` parameter removed from constructor and `WebConfiguration.systemService()` bean factory; `SystemServiceTest.getResources_heapMetricsAreNonZero()` added to assert `heapTotalMb > 0` and `heapUsedMb ∈ [0, heapTotalMb]`; all tests pass (`./gradlew test --tests "io.github.dsheirer.web.service.SystemServiceTest"`).

**Status refresh:** Resolved in current codebase.

---

### F-19 — CSP `media-src` Missing, Blocking Audio Player `blob:` URLs
**Severity:** Medium (audio playback broken in auth-enabled deployments)  
**Category:** Bug (CSP misconfiguration)  
**Regression risk:** None (additive directive)  
**Security dimension:** None (relaxes only `media-src`, adds no new privilege)

**Problem:** `JwtSecurityConfig.CSP_POLICY` did not include a `media-src` directive. Per the CSP spec, when `media-src` is absent the browser falls back to `default-src`, which was set to `'self'`. The audio player creates `blob:` object URLs from buffered audio chunks and passes them to an `<audio>` element. Because `blob:` was not permitted by `default-src`, the browser blocked the media load and logged:

```
Loading media from 'blob:http://localhost:18081/…' violates the following
Content Security Policy directive: "default-src 'self'". Note that
'media-src' was not explicitly set, so 'default-src' is used as a fallback.
The action has been blocked.
```

**Fix:** Added `media-src 'self' blob:` to `CSP_POLICY` in `JwtSecurityConfig`. This is the minimum necessary grant: same-origin audio endpoints (`'self'`) and the `blob:` URLs created client-side when buffering audio. No other fetch or execution surface is widened.

**Evidence:** Source change in `JwtSecurityConfig.java` (single line added to `CSP_POLICY` constant); `JwtSecurityConfigTest.cspPolicy_containsRequiredDirectives()` updated to assert `media-src 'self' blob:`; tests pass (`./gradlew test --tests "io.github.dsheirer.web.security.JwtSecurityConfigTest"`).

**Status refresh:** Resolved in current codebase.

---

## 6. Surface-by-Surface Assessment

### 6.1 Authentication and Authorization

**What it does:**  
JWT auth enforced by `JwtSecurityConfig` for `/api/**` when web auth is enabled, with `/api/v1/auth/**` remaining public for login, refresh, logout, and query-token issuance. `AuthController` issues 15-minute access tokens plus a 7-day `httpOnly; SameSite=Strict` refresh cookie, and those auth issuance paths are now rate-limited via `MutationRateLimiter`. All `/ws/**` paths remain explicitly unauthenticated — a documented design decision for LAN use.

**Correct:**  
- Bcrypt hashing with `BCryptPasswordEncoder` is properly applied
- Stateless session policy (`STATELESS`) prevents server-side session fixation
- CSRF disabled — appropriate for a stateless API
- Access token is kept in module memory only; no active `web/src` code uses `sessionStorage` or `localStorage` for auth secrets
- Refresh token is cookie-scoped to `/api/v1/auth/refresh`, rotated on refresh, and cleared on logout
- Login, refresh, query-token, and logout paths are rate-limited and covered by controller regression tests
- `JwtSecurityConfig` applies CSP headers on all responses
- Open-redirect guard in `routing.ts` (`sanitizeRedirectPath`) correctly rejects `//`-prefixed, `\`-containing, and external paths
- On `401`, authStore clears the in-memory token and redirects to `/login`

**Incomplete / Incorrect:**
- `/ws/**` remains `permitAll`: while documented, a compromised LAN host can still subscribe to STOMP topics with no auth challenge at all

**Risk:** Low-Medium for LAN deployment; still Medium for broader network exposure because WebSocket transport remains unauthenticated by design.

---

### 6.2 Dashboard

**What it does:**  
STOMP subscriptions to `/topic/system/status`, `/topic/events`, `/topic/channels/state`. Seeds from `systemApi.getStatus()` and `channelsApi.getAll()` on mount.

**Correct:** Subscription wiring matches plan. REST seed queries prevent empty state on load. Loading and error states rendered.

**Incomplete / Incorrect:**
- Global `ErrorBoundary` now contains render failures, but there is still no route-local boundary if finer-grained recovery is desired
- Inline STOMP subscription logic (see F-16) — duplicated with `NowPlaying`

---

### 6.3 NowPlaying (Monitoring)

**What it does:**  
Real-time call feed. Subscribes to `/topic/calls`, `/topic/channels/state`, `/topic/events`. Deferred filter support for channel/talkgroup focus.

**Correct:** Subscription topics match plan. Call card rendering correct.

**Incomplete / Incorrect:**
- No dirty-form protection for any filter settings (minor, as these are session state only)

**Current extension:**
- `/monitoring/events` now provides a dedicated `EventTable` backed by `GET /api/v1/events` plus live `/topic/events` merges.

---

### 6.4 Channel Management

**What it does:**  
`ChannelList` + `ChannelDetail`. Full CRUD via `channelsApi`. Channel start/stop. Per-channel STOMP subscriptions to `/topic/events/{channelUuid}` and `/topic/channels/signal`.

**Correct:**
- Per-channel event history seeded from `GET /api/v1/channels/{id}/events`
- Signal quality panel subscribes correctly to `/topic/channels/signal`
- Dual-path routing (`/channels/{id}` for numeric ID, `/channels/uuid/{uuid}` for UUID) works as implemented even though it deviates from the plan table
- Channel editing now has dirty-form blocking via `useBlocker` + confirmation flow
- Channel mutations are rate-limited in `ChannelController`

**Incomplete / Incorrect:**
- No material channel-specific blocker remains from F-01/F-02/F-03; the remaining risks are broader platform concerns such as limited E2E breadth and still-static reverse-proxy/STOMP validation.

---

### 6.5 Tuner Management

**What it does:**  
`TunerList`. Full tuner display, hardware gain/correction controls, enable/disable, frequency override, spectrum launch. Subscribes to `/topic/tuners/state`.

**Correct:** STOMP subscription wiring correct. REST calls match controller. Hardware-specific controls (LNA, IF, mixer, BGT, AGC) rendered conditionally via `hasHardwareControls()`.

- Advanced tuner controls now block navigation when the editor is dirty

**Incomplete / Incorrect:**
- `tunersApi.setFrequency` uses `PUT /tuners/frequency` (body-based) rather than `PUT /tuners/{id}/frequency` path-based form specified in plan. Both variants exist in `TunerController`, making this a documentation inconsistency rather than a functional bug.

---

### 6.6 Spectrum View

**What it does:**  
`SpectrumView` opens a binary WebSocket to `/ws/spectrum?tunerId={id}`. Custom binary frame decoder reads int64 center frequency (via `BigInt`), float32 sample rate, uint16 bin count, float32[] bins. Rendered on `<canvas>` with reconnect backoff.

**Correct:** Frame decode matches `WebSpectralService` frame layout exactly. `BigInt` used for int64 — DataView endianness handled correctly. Reconnect backoff implemented. `CaptureViewButton` produces PNG snapshot via `html-to-image`.

**Incomplete / Incorrect:**
- No fallback when `BigInt` is unavailable (very old browsers)

---

### 6.7 Audio Streaming

**What it does:**  
`AudioPlayer` with `MediaSource` + `useAudioStream`. Chunked MP3 from `/api/v1/audio/stream/{channelUuid}` or `/api/v1/audio/stream/all`. Auth header injected manually.

**Correct:** 200-chunk bounded queue in `WebAudioService` prevents unbounded memory growth. 5-second silent keepalive prevents MP3 stream parser stall. Orphan audit at 30s clears disconnected consumers.

**Incomplete / Incorrect:**
- Phase 4 verification items (mConsumerCount tracking test, virtual cable test) remain unchecked in the plan
- No dedicated regression test was found for the query-token fallback playback path used when browsers cannot send custom headers from media elements

---

### 6.8 Alias Management

**What it does:**  
`AliasList` + `aliases/:listName`. Full CRUD for alias lists and individual aliases. Priority, color, identifier assignment, action assignment.

**Correct:** Rate-limited mutations. Plan-specified DTO shapes match implementation.

- Alias editor now blocks navigation when dirty

**Incomplete / Incorrect:**
- No targeted frontend tests were found for the most complex alias editing flows.

---

### 6.9 Broadcast Management

**What it does:**  
Full CRUD for broadcast channels and their alias-list assignments.

**Correct:** Functional implementation present.

- Broadcast mutations are rate-limited
- Broadcast editor now blocks navigation when dirty

**Incomplete / Incorrect:**
- No targeted frontend tests were found for alias-list assignment flows.

---

### 6.10 Map View

**What it does:**  
Leaflet map displaying geo-tagged events. STOMP subscription to `/topic/map/entities`. REST seed from `GET /api/v1/map/entities`. Default view persisted via `PUT /api/v1/map/view`.

**Correct:** STOMP wiring correct. Initial REST load correct. View persistence correct.

**Incomplete / Incorrect:**
- Map tile provider is OpenStreetMap (`tile.openstreetmap.org`) — external network request from a LAN-deployed tool. The current CSP now explicitly allows this origin, so any future tile-provider change must keep CSP aligned.
- No offline tile fallback.

---

### 6.11 Diagnostics

**What it does:**  
Polls `GET /system/status` and `GET /system/resources` every 5 seconds. Downloads processing report and thread dump via canonical GET endpoints (with POST compatibility aliases preserved server-side). Log viewer reads `WebLogBuffer` via REST.

**Correct:**
- Log ring buffer in `WebLogBuffer` prevents unbounded memory growth.
- `Diagnostics` now consumes the dedicated `/system/resources` contract for CPU, heap, and thread metrics.
- Diagnostics report downloads now use canonical GET routes, and the processing-report flow is covered by focused Playwright validation.

**Incomplete / Incorrect:**
- No live STOMP subscription — all metrics are REST-polled. A 5-second poll interval is acceptable but creates visual lag compared to STOMP push.

---

### 6.12 Recording Management

**What it does:**  
`RecordingList` polls every 15 seconds. `MessageRecordingViewer` accepts `.bits` file uploads and decodes via `POST /api/v1/recordings/decode`.

**Correct:** `.bits` file type validation in `MessageRecordingViewer` prevents invalid uploads. Stable key generation for decoded messages avoids React reconciliation issues with duplicate rows. `RecordingList` now subscribes to `/topic/recordings` and merges newly completed recordings live while keeping its 15-second poll for eventual consistency.

**Incomplete / Incorrect:**
- Only auth/diagnostics flows have live browser coverage so far; recording/report/JMBE user journeys still lack end-to-end validation.

---

### 6.13 Settings

**What it does:**  
12 settings sections: application, web, directories, display, calls, recording, mp3, tuners, audio, talkgroups, jmbe, calibration. Backed by `preferencesApi.get/update`, `jmbeApi`, and `calibrationApi`.

**Correct:** JMBE install section uses STOMP `/topic/jmbe/status` for live progress. Calibration section uses STOMP subscription for live calibration progress. All 12 sections accounted for.

- Save-capable settings sections now participate in the shared dirty-form guard before route changes or page unload
- Calibration status now aligns with the canonical `/api/v1/calibration/status` route and the generated client.

**Incomplete / Incorrect:**
- Broader regression coverage across settings save flows remains thin even though the previously documented path drift is resolved.

---

### 6.14 Radio Reference Integration

**What it does:**  
`RadioReference.tsx` — login, browse systems/sites/channels by state/county, and import talkgroup/channel data directly into the playlist.

**Correct:** Full CRUD import flow present. Error handling for failed login and API errors present.

**Incomplete / Incorrect:**
- RadioReference credentials are entered in-page and passed directly to `IntegrationController`. No evidence these are persisted as plaintex (they flow through `IntegrationService` to the RR API and are not stored by sdrtrunk). This is correct behavior.

---

### 6.15 Rate Limiting

**What it does:**  
`MutationRateLimiter` uses a Guava `LoadingCache` of `RateLimiter` instances keyed by client IP (via `X-Forwarded-For` then `getRemoteAddr()`). 30-minute expiry, 10,000 max entries. RPS read from `WebServerPreference`.

**Correct:** Implementation is sound. IP extraction correctly prefers the `X-Forwarded-For` header for reverse-proxy deployments.

- `ChannelController`, `BroadcastController`, `AuthController`, `DiagnosticsController` report downloads, and `RecordingController` decode paths now use it, with focused regression coverage for the higher-risk routes

**Incomplete / Incorrect:**
- No live saturation or multi-node verification was performed; the limiter is still an in-process, per-node control rather than a distributed protection layer.

---

### 6.16 Exception Handling

**What it does:**  
`GlobalExceptionHandler` maps typed exceptions to RFC 9457 `ProblemDetail` responses:

| Exception | HTTP Status |
|---|---|
| `BadRequestException` | 400 |
| `NoSuchElementException` | 404 |
| `NoResourceFoundException` | 404 |
| `IllegalArgumentException` | 422 |
| `InternalServerException` | 500 |
| `FxThreadTimeoutException` | 503 |
| `MethodArgumentNotValidException` | 422 |
| `MethodArgumentTypeMismatchException` | 422 |
| `AccessDeniedException` | 403 |
| `AuthenticationException` | 401 |
| `HttpMessageNotReadableException` | 400 |

**Correct:** RFC 9457 shapes are consistent. `urn:sdrtrunk:error:*` URNs are used for type discrimination. Rejected values are sanitised before logging (credential fields redacted). `FxThreadTimeoutException` now maps to a dedicated 503 response, and the generic `@ExceptionHandler(Exception.class)` fallback logs unexpected failures while returning a safe 500 payload.

---

## 7. Cross-Cutting Assessment

### 7.1 Validation

**Backend:** `@Valid` annotations on request bodies in controllers trigger `MethodArgumentNotValidException` → 422 with per-field error map. `BadRequestException` thrown manually for semantic validation. Coverage is good where `@Valid` is applied.

**Gap:** Some mutation endpoints accept raw string fields (`color`, `protocol`, `type`) that are validated by `Enum.valueOf` or business logic. If an invalid value slips past `@Valid`, it surfaces as `IllegalArgumentException` → 422. This is acceptable but the 422 shape will not include a `field` pointer — harder to surface to the user.

**Frontend:** Client-side validation is minimal. Most forms submit and rely on 422 responses to show inline errors. No `zod` schema validation on form values before submission.

---

### 7.2 Error Handling

**Backend:** `ProblemDetail` shapes are returned consistently. The `getApiErrorMessage()` helper in `client.ts` correctly extracts `detail` from ProblemDetail JSON.

**Frontend:** Individual components use `try/catch` around mutation calls and display inline error banners. A global `ErrorBoundary` now catches uncaught render errors, but there is still no structured client-side error telemetry.

**Gap:** STOMP message parse errors (malformed JSON) are not caught in `useStompSubscription`. If a backend publishes a malformed message on a topic, the `JSON.parse` will throw an uncaught exception that React propagates as an unhandled promise rejection (or synchronous render error if the state update triggers an invalid-shape render).

---

### 7.3 Loading and Empty States

**Correct:** Most pages show loading spinners during initial REST fetch (TanStack Query `isLoading`). Most pages show empty-state messages when query returns an empty array.

**Gap:** STOMP-only data (e.g., calibration progress, JMBE install progress) shows no loading state while waiting for the first STOMP message. If the STOMP connection is temporarily down, the UI shows stale or no data with no indication.

---

### 7.4 Routing

Routing is `createBrowserRouter` (HTML5 history). `sanitizeRedirectPath` guards the `next` query parameter on `/login`. All routes lazy-loaded.

**Current state:** `/monitoring/events` is now registered and the route tree includes a catch-all `*` → `NotFound` fallback.

---

### 7.5 Concurrency and Race Conditions

**Frontend:** TanStack Query's `staleTime` / `gcTime` defaults prevent most stale-fetch races. Mutation results trigger cache invalidation correctly in most pages.

**Backend:** `FxThreadHelper` dispatches mutations to the FX thread serially via `CountDownLatch`. This serialises FX-thread mutations correctly but means concurrent REST mutations queue on the FX thread under load.

**Gap:** A rapid double-submit (e.g., double-clicking a "Start Channel" button) will result in two `POST /channels/{id}/start` requests. The first may succeed and the second fail with a conflict error. The UI does not disable the button during inflight mutations in all cases.

---

### 7.6 Dirty-Form Handling

**Implemented on the audited save-capable surfaces.** Dirty guards now exist in `ChannelDetail`, `AliasList`, `Broadcasts`, `ChannelMaps`, `TunerList` advanced controls, and the save-capable sections of `Settings`. The remaining gap is test coverage rather than a known missing blocker on a major editor surface.

---

### 7.7 Accessibility and Responsiveness

**Not audited in depth.** The application uses Tailwind + shadcn/ui components, which provide reasonable baseline accessibility (ARIA roles on buttons, keyboard navigation in modals). No screen-reader testing was performed.

Responsive design: Phase 7 checkboxes indicate this is planned but not yet polished. The Spectrum canvas and some tuner detail tables will overflow on small viewports.

---

### 7.8 Persistence and Reload

After a hard page reload:
- In-memory access token is lost; the UI returns to the login flow
- Refresh cookie remains available to `/api/v1/auth/refresh`, but no automatic bootstrap refresh was verified in scope of this audit
- TanStack Query cache is cleared; all data re-fetched from REST
- STOMP connection re-established after re-authentication
- Spectrum binary WS re-established by `SpectrumView`

**Gap:** Reload now favors security over seamless persistence: users authenticate again after a full reload even with a valid refresh cookie. This is safer than Web Storage persistence, but it is still a UX trade-off worth documenting.

---

### 7.9 Upgrade and Migration Behavior

**Playlist XML:** Jackson XML migration is not version-gated. Adding new required DTO fields without `@JsonProperty(required=false)` defaults will break deserialization of existing playlist files on upgrade.

**Preferences:** Same risk. No explicit schema versioning observed.

**Frontend-to-backend version skew:** No `X-API-Version` header or `version` field in `GET /system/info` response was confirmed in scope of this audit. If a user runs an older frontend against a newer backend (or vice versa), there is no negotiation mechanism.

---

### 7.10 Security: CORS, CSP, and Origin Policy

| Control | Status |
|---|---|
| CORS for `/api/**` | ✅ `WebConfiguration.addCorsMappings` with configurable `web.cors.allowed-origins` |
| CORS for `/ws/spectrum` | ✅ `BinaryWebSocketConfiguration` CORS handler |
| CORS for `/ws/stomp` (SockJS) | Spring WebSocket CORS handled by `WebMvcConfigurer` registration; same `allowedOrigins` applied |
| CSP | ✅ Configured in `JwtSecurityConfig` |
| CSRF | Disabled (correct for stateless API) |
| Clickjacking (`X-Frame-Options`) | ✅ Covered functionally by CSP `frame-ancestors 'none'`; `X-Frame-Options` not separately verified |
| `X-Content-Type-Options` | Not verified |
| HSTS | Not applicable (HTTP-only LAN deployment) |

**Open-redirect:** Properly guarded by `sanitizeRedirectPath`.

---

### 7.11 Observability

**Backend:** `WebLogBuffer` ring buffer feeds `DiagnosticsController`. Spring's default `/actuator` endpoints are not enabled for external access (not observed in security config).

**Frontend:** No Sentry, no `window.onerror` global handler, and no structured error reporting. `ErrorBoundary` now provides operator-visible recovery UI, but there is still no central client-side telemetry.

---

### 7.12 Live Transport Lifecycle

**STOMP:**
- Connect → subscribe in `AppShell` on mount
- Disconnect on `AppShell` unmount
- 5-second reconnect delay
- 10-second incoming/outgoing heartbeat negotiated on both client and server
- Topics remain subscribed for the lifetime of the page, correctly cleaned up in `useStompSubscription` return function

**Binary WS (Spectrum):**
- Opened by `SpectrumView` on mount with exponential backoff reconnect
- Close on component unmount (confirmed)
- No auth challenge — spec-alignment with `/ws/**` exemption

**Chunked audio:**
- `MediaSource` + `SourceBuffer` approach; buffer trim prevents unbounded growth
- Auth header injected via `fetch` using the Bearer access token; short-lived query-token fallback exists for environments where native media playback cannot send headers
- Connection refresh on 401 triggers re-login

---

### 7.13 Performance

No load testing was possible with source-only review. Observations:

- `RecordingList` 15-second poll: acceptable for LAN
- `Diagnostics` 5-second poll: acceptable
- Spectrum canvas: 60 fps paint loop; performance depends on bin count (up to 2048+ bins); no FFT decimation on the frontend
- STOMP message throughput for a heavily trunked P25 system could be high (`/topic/events` fires on every decoded frame); `NowPlaying` and `Dashboard` receive all events and must filter client-side

---

### 7.14 Test Coverage

| Area | Tests Present | Gap |
|---|---|---|
| `AliasController` | Via `Phase2ControllerTest` / `Phase3ControllerTest` | Partial |
| `CalibrationController` | `CalibrationControllerTest` | ✅ |
| `ChannelMapController` | `ChannelMapControllerTest` | ✅ |
| `IntegrationController` | `IntegrationControllerTest` | ✅ |
| `MapController` | `MapControllerTest` | ✅ |
| `PlaylistController` | `PlaylistControllerTest` | ✅ |
| `MutationRateLimiter` | `MutationRateLimitedControllerTest` | ✅ |
| `WebEventBridgeService` | `WebEventBridgeServiceTest` | ✅ Decode latency + recording publish coverage |
| `JwtSecurityConfig` | `JwtSecurityConfigTest` | ✅ Auth + CSP behavior |
| `ChannelController` | `ChannelControllerTest` | ✅ Rate-limit regression coverage |
| `BroadcastController` | `BroadcastControllerTest` | ✅ Rate-limit regression coverage |
| `AudioController` | `AudioControllerTest` | ✅ Null/blank name → 400; valid name → 200 (added since F-14 refresh) |
| `DiagnosticsController` | `DiagnosticsControllerTest` | ✅ GET/POST report-download contract coverage |
| `RecordingController` | `MutationRateLimitedControllerTest` | ⚠ Decode rate-limit slice only; no upload-size-cap coverage (see F-23) |
| `TunerController` | None | ❌ |
| `SystemController` | `WebControllerTest` | ✅ System status/info/resources coverage |
| `IconController` | None | ❌ |
| `JmbeController` | None | ❌ |
| `PreferenceController` | None | ❌ |
| `SpectrumController` | None | ❌ |
| Service facades | `IconServiceTest`, `TunerServiceTest`, `SystemServiceTest`, `CalibrationServiceTest`, `ChannelServiceTest`, `EventServiceTest`, `IntegrationServiceTest`, `JmbeServiceTest`, `MapEntityServiceTest`, `PlaylistServiceTest`, `PreferenceServiceTest`, `RecordingServiceTest`, `ServicePersistenceTest` | ✅ Service-level coverage added across all domains; `TunerServiceTest` covers only Bias-T path; `SystemServiceTest` covers only constructor/`getResources` |
| Frontend unit tests | `useChannelTypeOptions.test.ts`, `stableEvents.test.ts`, `ChannelDetail.test.ts`, `settingsDirty.test.ts`, `recordings.test.ts`, `stompStore.test.ts`, `authRouting.test.ts`, `ErrorBoundary.test.ts`, `useLiveEvents.test.ts`, `useSystemStatus.test.ts`, `ErrorBoundary.integration.test.tsx` | ⚠ 43 tests across 11 files; utility/store/hook/class-state coverage present; page/component integration coverage still thin |
| E2E tests | `auth-and-diagnostics.spec.ts` | ✅ Baseline auth/diagnostics browser coverage |

The `MutationRateLimitedControllerTest`, `JwtSecurityConfigTest`, auth/diagnostics/channel/broadcast/audio/event controller tests, 13 service-level test classes, and 43 frontend utility/hook/store tests now provide meaningful coverage across a wider portion of the stack. Frontend regression coverage includes auth redirect sanitization, `ErrorBoundary` reset behavior, STOMP heartbeat wiring, and DTO guard predicates. Playwright covers the first live auth/diagnostics browser flows.

Coverage remains thin for: Tuner, Icon, Jmbe, Preference, and Spectrum controllers (no dedicated controller test class); the RecordingList in-browser audio playback path under auth; the sign-out refresh-cookie revocation flow; and broader end-to-end user journeys beyond auth/diagnostics.

---

## 8. End-to-End Results

Focused live validation was performed against the embedded app at `http://127.0.0.1:18080` with web auth enabled. The table below distinguishes flows verified in Playwright from those still assessed by static analysis only.

| Flow | Method | Result | Notes |
|---|---|---|---|
| Login redirect → requested route resume | Playwright + live server | ✅ Verified | Visiting `/diagnostics` while logged out redirected to `/login`, then resumed `/diagnostics` after successful auth |
| Login → Dashboard → live STOMP status updates | Playwright + live server | ✅ Baseline verified | Dashboard loaded after auth and rendered a live-updates connection state; reconnect behavior under real proxy interruption is still untested |
| Diagnostics report download | Playwright + live server | ✅ Verified | `Download Processing Report` triggered `GET /api/v1/diagnostics/reports/processing` and returned an attachment response |
| Tune SDR → open Spectrum view → binary WS frames | Static analysis | ✅ Frame decode correct | Cannot confirm frame timing |
| Start a channel → observe `/topic/channels/state` update | Static analysis | ✅ Bridge wiring present | Controller rate limiter now protects the mutation path |
| Create alias → assign identifier → save | Static analysis | ✅ Guarded | Alias editor is dirty-guarded; no live browser verification was performed |
| Complete recording → RecordingList updates | Static analysis | ✅ Live update path present | `/topic/recordings` push plus 15-second polling fallback |
| Navigate away from unsaved channel edit | Static analysis | ✅ Guarded | `useBlocker` + confirmation modal present |
| Page crash (component throw) → recovery | Static analysis + unit tests | ⚠ Partial recovery | Global `ErrorBoundary` fallback present; reset-key recovery logic is unit-tested, but there is still no route-local recovery |
| STOMP heartbeat idle → proxy timeout → reconnect | Static analysis | ✅ Heartbeat negotiation present | 10-second client/server heartbeat configured; reconnect semantics still not live-tested |
| Auth credential XSS read from browser storage | Static analysis | ✅ Mitigated | No Web Storage auth secrets in active frontend source; CSP present |
| Install JMBE → live progress via STOMP | Static analysis | ✅ Topic wiring present | In-controller publish pattern confirmed |
| Calibrate tuner → live progress via STOMP | Static analysis | ✅ CalibrationSection subscribes correctly | |
| RadioReference import → playlist update | Static analysis | ✅ Import flow present | |
| Rate limit flood on channel start | Static analysis | ✅ Protected | `ChannelController` limiter present; no live saturation test performed |
| POST /recordings/decode with large .bits file | Controller test + source review | ✅ Protected | `MutationRateLimitedControllerTest` covers the 429 path; no saturation benchmark was performed |

---

## 9. Risk Summary

### Release Risk: **LOW** (for trusted-LAN internal use and public beta)

All medium-severity findings (F-20, F-21) are now resolved, reducing the beta release risk profile. The sign-out refresh-cookie gap (F-20) and the RecordingList audio player auth failure (F-21) are both closed. The remaining lower-priority findings (F-22, F-23, F-24) are also resolved. Residual beta risk is now concentrated in partial generated-client migration (F-11), limited live browser E2E coverage, and the remaining Phase 7 items (reverse proxy, notifications, shortcuts, theme) that are planned but not yet started.

### Data-Loss Risk: **LOW**

The major unsaved-edit gaps identified by this audit are now covered. Residual risk comes mostly from future regression potential rather than a known active data-loss path.

### Regression Risk: **LOW-MEDIUM**

F-11 (partial generated-client migration) is still the primary regression driver. The risk is lower than in the original audit state because auth/system/diagnostics/calibration now flow through generated operations, but unmigrated wrapper surfaces can still drift silently if regeneration and wrapper cleanup do not happen together.

### Operational Risk: **LOW**

The prior silent-loss risk from missing STOMP heartbeats is reduced now that the client and server negotiate 10-second heartbeats, and focused live validation exercised the auth/diagnostics baseline. Remaining operational risk comes primarily from the lack of live reverse-proxy testing and incomplete end-to-end coverage of the broader console.

### Concurrency and Integrity Risk: **LOW**

FX-thread serialization via `FxThreadHelper` is sound. Double-submit is possible but results in a conflict error rather than silent data corruption.

### Security Risk: **MEDIUM** (for internet-facing), **LOW-MEDIUM** (for LAN)

Relative to the prior audit state:
- CSP is now present
- Browser auth secrets are no longer stored in Web Storage
- Channel, broadcast, audio, preference, JMBE, tuner, and icon mutations are rate-limited
- Auth issuance, diagnostics report generation, and recording decode paths are now rate-limited

New exposure identified in pass 2 (all now resolved):
- ~~F-20: sign-out does not revoke the `httpOnly` refresh cookie on the server — a process holding the cookie can still obtain access tokens after the user signs out~~ ✓
- ~~F-23: unbounded `.bits` upload on the decode endpoint (authenticated, but resource risk)~~ ✓

Remaining exposure is concentrated in the intentionally `permitAll` `/ws/**` model, the query-token fallback's dependence on TLS and careful logging hygiene, and any future XSS sink that would still execute within the constrained CSP.

For any internet-facing deployment (not the stated design intent), the risk escalates to Critical.

---

## 10. Recommended Actions

### Immediate (before beta)

| Priority | Action | Finding |
|---|---|---|
| ~~P1~~ | ~~Fix sign-out flow: call `authApi.logout()` from `authStore.logout()` before clearing local state~~ | ~~F-20~~ ✓ |
| ~~P1~~ | ~~Fix `RecordingList` audio player: use query-token or blob-URL approach instead of plain `<audio src>`~~ | ~~F-21~~ ✓ |
| P1 | Expand Playwright coverage beyond auth/diagnostics to the remaining P0 operator flows (channel control, tuner control, recordings, settings save, and at least one live transport path) | §7.14, §8 |

### Near-Term (current phase completion)

| Priority | Action | Finding |
|---|---|---|
| ~~P2~~ | ~~Add upload size cap on `POST /recordings/decode` (derive pattern from `IconController.MAX_ICON_UPLOAD_BYTES`)~~ | ~~F-23~~ ✓ |
| ~~P2~~ | ~~Harden `EventTable` STOMP handler with array-vs-object normalisation matching `useLiveEvents`~~ | ~~F-22~~ ✓ |
| ~~P2~~ | ~~Address JMBE `getLatestRelease` blocking: cache with TTL or move GitHub call to the dedicated releases endpoint only~~ | ~~F-24~~ ✓ |
| P2 | Continue migrating remaining `client.ts` domains to the generated SDK and keep regeneration coupled to backend API changes | F-11 |
| P2 | Add focused controller coverage for still-uncovered web controllers (Tuner, Icon, Jmbe, Preference, Spectrum) and broader recording workflows | §7.14 |

### Structural / Architectural Follow-Ups

| Priority | Action | Finding |
|---|---|---|
| P2 | Keep `npm run generate-api` as the canonical source for API shape; avoid direct edits to `web/src/api/generated/` and keep the compatibility wrapper thin | F-11 |
| P3 | Extract inline STOMP subscription logic into named hooks (`useLiveEvents`, `useChannelState`, `useSystemStatus`) for testability | F-16 |
| P3 | Verify and document `X-Frame-Options: DENY` and `X-Content-Type-Options: nosniff` are set by Spring Security defaults or explicit config | §7.10 |
| P3 | Document the `/ws/**` `permitAll` design decision in `JwtSecurityConfig` with explicit LAN-only caveats and a future authenticated-WebSocket plan | §6.1 |

### Remaining Phase 7 Work

| Action | Dependency |
|---|---|
| Reverse-proxy base-path (`server.servlet.context-path` + `VITE_BASE_URL`) | Required for production-style reverse-proxy deployments |
| Broader Playwright suite covering all P0 flows | Required to close the remaining §7.14 / §8 test gap |
| Responsive design pass | Required for tablet/mobile operators |

---

*End of audit report.*
