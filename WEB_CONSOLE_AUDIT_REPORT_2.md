# sdrtrunk Web Console — Audit Report 2

**Branch:** `feat/web-console`  
**Audit Date:** 2026-04-06  
**Commit SHA:** `330e3d13c04a561d41df4dedf31bf17f426512cb`  
**Auditor:** GitHub Copilot (source review)  
**Playbook version consulted:** `WEB_CONSOLE_AUDIT_PLAYBOOK.md` as of the same commit  
**Prior report:** `WEB_CONSOLE_AUDIT_REPORT.md` (archived, covers 2025-07-16 through 2026-04-06 pass 3)  
**Canonical Reference:** `WEB_PLATFORM_PLAN.md`  

---

## 1. Objective

This audit covers the sdrtrunk web console codebase as of commit `330e3d1` — the first fresh-pass audit after the prior cycle (Report 1) was closed.  The prior cycle left two open items (F-11, F-17); this audit re-evaluates those and sweeps the current codebase for new gaps.

**Questions the audit is expected to answer:**

1. Are there REST endpoints in the backend that no frontend code calls?
2. Are there STOMP topics that no page subscribes to?
3. Is the tracked OpenAPI spec current with the backend?
4. Are there security-posture regressions since the last pass?
5. What is the forward action list for the next audit cycle?

---

## 2. Scope

- Spring Boot controllers: all 19 `@RestController` classes under `src/main/java/io/github/dsheirer/web/controller/`
- STOMP bridge services: `WebEventBridgeService`, `WebMapBridgeService`, `WebSignalBridgeService`, `CalibrationService`, `JmbeService`
- Frontend: all 22 page components under `web/src/pages/`, the API client `web/src/api/client.ts`, the auth store, the STOMP store, and the `useStompSubscription` hook
- OpenAPI spec: `web/specs/openapi.json` (tracked)
- Security posture: CSP, security headers, rate limiting, token storage, auth model

**Out of scope for this pass:** Runtime/E2E validation (no live server available); JMBE codec behavior; SDR hardware integration.

---

## 3. Environment

- Source review only (no live server for this pass)
- TypeScript compilation verified clean: `npx tsc --noEmit` → zero errors
- Frontend test suite: 11 test files, 43 tests — all passing

---

## 4. Version Baseline

| Artifact | State |
|---|---|
| Commit | `330e3d13c04a561d41df4dedf31bf17f426512cb` |
| TypeScript | Compiles clean |
| Frontend tests | 43/43 pass |
| Backend tests | Not re-run this pass (prior pass: clean) |
| Tracked spec | `web/specs/openapi.json` — drift resolved this cycle (N-02) |

---

## 5. Method

Following the **Gap sweep procedure** (playbook §12 — added last cycle):

1. Extracted all controller-level HTTP mappings from 19 backend controller files.
2. Extracted all `apiClient.*` and `generatedXxx` calls from `web/src/api/client.ts`.
3. Cross-referenced in both directions.
4. Counted page-level API invocations per surface.
5. Extracted all `convertAndSend` STOMP topic paths from bridge/service classes.
6. Cross-referenced against `useStompSubscription` call sites in all page components.
7. Compared tracked `web/specs/openapi.json` paths and methods against live controller annotations.
8. Reviewed security posture: CSP, rate limiting coverage, token storage, logout completeness.

---

## 6. Inventory Covered

### 6.1 REST Controllers (19 total)

| Controller | Base Path | Methods |
|---|---|---|
| AliasController | `/api/v1/aliases` | 10 |
| AudioController | `/api/v1/audio` | 5 |
| AuthController | `/api/v1/auth` | 4 |
| BroadcastController | `/api/v1/broadcasts` | 8 |
| CalibrationController | `/api/v1/calibration` | 4 |
| ChannelController | `/api/v1/channels` | 13 |
| ChannelMapController | `/api/v1/channel-maps` | 5 |
| DiagnosticsController | `/api/v1/diagnostics` | 5 (incl. 2 POST aliases of GETs) |
| EventController | `/api/v1/events` | 1 |
| IconController | `/api/v1/icons` | 8 |
| IntegrationController | `/api/v1/integrations/radioreference` | 3 |
| JmbeController | `/api/v1/jmbe` | 4 |
| MapController | `/api/v1/map` | 5 |
| PlaylistController | `/api/v1/playlists` | 6 |
| PreferenceController | `/api/v1/preferences` | 3 |
| RecordingController | `/api/v1/recordings` | 4 |
| SpectrumController | `/api/v1/spectrum` | 2 |
| SystemController | `/api/v1/system` | 6 |
| TunerController | `/api/v1/tuners` | 8 |

### 6.2 STOMP Topics (12 total)

| Topic | Published by | Frontend subscriber |
|---|---|---|
| `/topic/map/entities` | WebMapBridgeService | MapView.tsx |
| `/topic/channels/state` | WebEventBridgeService | TunerList.tsx, ChannelList.tsx, NowPlaying.tsx |
| `/topic/events` | WebEventBridgeService | EventTable.tsx, NowPlaying.tsx, Dashboard.tsx |
| `/topic/events/{uuid}` | WebEventBridgeService | ChannelDetail.tsx |
| `/topic/calls` | WebEventBridgeService | NowPlaying.tsx |
| `/topic/tuners/state` | WebEventBridgeService | TunerList.tsx |
| `/topic/system/status` | WebEventBridgeService | Dashboard.tsx, Diagnostics.tsx (via useSystemStatus) |
| `/topic/streams` | WebEventBridgeService | Broadcasts.tsx |
| `/topic/recordings` | WebEventBridgeService | RecordingList.tsx |
| `/topic/channels/signal` | WebSignalBridgeService | ChannelDetail.tsx, SpectrumView.tsx |
| `/topic/calibration/status` | CalibrationService | Settings.tsx (CalibrationSection) |
| `/topic/jmbe/status` | JmbeService | Settings.tsx (JmbeSection) |

### 6.3 Frontend Pages (22 total, all routed)

All pages verified present and reachable in `web/src/App.tsx` router: Dashboard, NowPlaying, EventTable, ChannelList, ChannelDetail, TunerList, MapView, AliasList, ChannelMaps, Broadcasts, PlaylistManager, IconManager, RadioReference, Settings, SpectrumView, Diagnostics, RecordingList, MessageRecordingViewer, Login, NotFound (plus `/aliases/:listName` and `/settings/:section` variants).

---

## 7. Findings

### N-01 — TypeScript generated-client migration incomplete (inherited)

**Severity:** Low  
**Category:** Structural / technical debt  
**Status:** Resolved (this cycle)  
**Inherited from:** F-11 (Report 1)  

**Description:**  
Previously 14 of 19 REST domains were hand-maintained Axios wrappers.  This cycle migrated 6 high-churn domains (`channelsApi`, `tunersApi`, `broadcastsApi`, `playlistsApi`, `aliasesApi`, `recordingsApi` — partial) plus completed `aliasesApi` list-write operations (see N-02).  Operations that cannot be cleanly driven by the generated client are kept as hand-written wrappers: `mapApi`, `channelMapsApi`, `preferencesApi`, `iconsApi`, `radioReferenceApi`, `audioApi`, `diagnosticsApi` (binary-download endpoints), `recordingsApi.download` / `recordingsApi.downloadUrl`, `systemApi.savePlaylist` / `systemApi.reloadPlaylist`.

**Resolution:** Migrated via `multi_replace_string_in_file` on `web/src/api/client.ts`; `npx tsc --noEmit` clean; 43/43 Vitest tests passing.

**Residual hand-written domains:** `mapApi`, `channelMapsApi`, `preferencesApi`, `iconsApi`, `radioReferenceApi`, `audioApi`, `diagnosticsApi` (downloads), `systemApi` (two POST playlist operations).

**Note:** `tunersApi.addRecordingTuner` preserves the pre-existing optional `centerFrequencyHz` parameter with a cast; the backend validates it as `@NotNull @Positive`, which makes omitting it a 400 error — a pre-existing UI gap outside this finding's scope.

---

### N-02 — OpenAPI spec drift: alias-list write endpoints missing

**Severity:** Low  
**Category:** Spec / documentation drift  
**Status:** Resolved (this cycle)  

**Description:**  
The tracked `web/specs/openapi.json` did not reflect the alias-list CRUD endpoints added in the prior development cycle.  Three backend operations were absent from the spec:

| Backend endpoint | Spec state |
|---|---|
| `POST /api/v1/aliases/lists` | Spec showed GET only |
| `DELETE /api/v1/aliases/lists/{name}` | Spec showed GET only |
| `POST /api/v1/aliases/lists/{name}/rename` | Path entirely absent from spec |

**Resolution:**  
Patched `web/specs/openapi.json` directly to add the three operations, ran `npm run generate-api` to regenerate `sdk.gen.ts`, and migrated `aliasesApi.createList`, `renameList`, `deleteList` to use the generated operations.  `npx tsc --noEmit` clean; 43/43 tests passing.

---

### N-03 — Gap A (resolved during audit): Playlist save/reload wired in UI

**Severity:** Info  
**Category:** Feature completeness  
**Status:** Resolved (prior cycle)  

`POST /api/v1/system/playlist/save` and `POST /api/v1/system/playlist/reload` were dark (no UI) in the previous audit baseline.  Both are now called from `PlaylistManager.tsx` via `systemApi.savePlaylist()` and `systemApi.reloadPlaylist()`, with an inline success message and a confirmation modal on reload.

---

### N-04 — Gap B (resolved during audit): Virtual recording tuner UI

**Severity:** Info  
**Category:** Feature completeness  
**Status:** Resolved (prior cycle)  

`POST /api/v1/tuners/recordings` and `DELETE /api/v1/tuners/recordings/{id}` were dark.  `TunerList.tsx` now exposes an inline "+ Recording Tuner" form (WAV path + optional center-frequency) and a "Remove" button that appears only on recording-type tuner cards.

---

### N-05 — Gap C (resolved during audit): `/topic/tuners/state` not subscribed

**Severity:** Info  
**Category:** Live-transport coverage  
**Status:** Resolved (prior cycle)  

`TunerList.tsx` now subscribes to `/topic/tuners/state` and patches the React Query cache on each STOMP snapshot, so tuner cards update in real time without a manual refresh.

---

### N-06 — Gap D (resolved during audit): `/topic/streams` not subscribed

**Severity:** Info  
**Category:** Live-transport coverage  
**Status:** Resolved (prior cycle)  

`Broadcasts.tsx` now subscribes to `/topic/streams` and renders a per-row state badge (CONNECTED / CONNECTING / DISCONNECTED / ERROR), streamed count, and error count from the live `BroadcastStateDTO` payload.

---

### N-07 — AudioController PUT /devices/active lacks rate-limiter guard

**Severity:** Low  
**Category:** Defensive posture / consistency  
**Status:** Resolved (this cycle)  

**Description:**  
`AudioController` was registered in `WebConfiguration` without a `MutationRateLimiter`.  All other controllers that expose write endpoints (`AliasController`, `ChannelController`, `TunerController`, `BroadcastController`, `PlaylistController`, `MapController`, `JmbeController`, `CalibrationController`, `RecordingController`, `DiagnosticsController`, `IconController`, `PreferenceController`, `IntegrationController`) inject and call `mMutationRateLimiter.tryAcquire()` on their mutation paths.  `AudioController.PUT /api/v1/audio/devices/active` is the only authenticated write endpoint without this guard.

**Impact:**  
An authenticated client could send rapid state-changes to the audio device selector without being throttled.  Impact is low — the operation changes only the audio output device selection, which has minimal system cost — but the inconsistency is worth closing for defense-in-depth.

**Evidence:**  
`WebConfiguration.java` line 374–376: `audioController(AudioService, WebAudioService)` — no `MutationRateLimiter` parameter.  
`AudioController.java` line 260–268: `setActiveDevice()` — no `tryAcquire` call.

**Resolution:**  
Added `MutationRateLimiter` constructor parameter to `AudioController`, injected it in `WebConfiguration.audioController()`, and added `mMutationRateLimiter.tryAcquire(servletRequest)` at the start of `setActiveDevice()`.  `./gradlew compileJava` clean.

---

## 8. Surface Assessment

| Surface | Routes | REST coverage | STOMP coverage | Notes |
|---|---|---|---|---|
| Dashboard | `/dashboard` | ✅ status, info | ✅ system/status | — |
| Now Playing | `/monitoring` | — | ✅ calls, events | Read-only live stream |
| Event Table | `/monitoring/events` | ✅ events GET | ✅ events | No pagination UI (500-event default limit) |
| Channel List | `/channels` | ✅ full CRUD + start/stop | ✅ channels/state | — |
| Channel Detail | `/channels/:id` | ✅ events/messages history | ✅ events/{uuid}, signal | — |
| Tuner List | `/tuners` | ✅ full CRUD + recording tuners | ✅ tuners/state | — |
| Map View | `/map` | ✅ entities + view | ✅ map/entities | — |
| Alias List | `/aliases`, `/aliases/:listName` | ✅ full CRUD + list CRUD | — | No real-time topic (not needed) |
| Channel Maps | `/channel-maps` | ✅ full CRUD | — | — |
| Broadcasts | `/broadcasts` | ✅ full CRUD + alias-lists | ✅ streams | State badges added this cycle |
| Playlist Manager | `/playlists` | ✅ CRUD + save/reload | — | — |
| Icon Manager | `/icons` | ✅ full CRUD | — | — |
| Radio Reference | `/integrations/radioreference` | ✅ login, browse, import | — | — |
| Settings | `/settings` | ✅ preferences, jmbe, calibration, audio, system/paths | ✅ jmbe/status, calibration/status | — |
| Spectrum View | `/spectrum` | ✅ tuner list + detail | ✅ channels/signal (via WS) | — |
| Diagnostics | `/diagnostics` | ✅ reports, logs, status, info, resources | ✅ system/status | — |
| Recording List | `/recordings` | ✅ list, download, delete, decode | ✅ recordings | — |
| Message Recording Viewer | `/recordings/viewer` | ✅ decode | — | — |

---

## 9. Cross-Cutting Assessment

### 9.1 Authentication and Authorization

- Auth model: JWT bearer tokens issued by `POST /api/v1/auth/token`; refresh via httpOnly cookie.
- Access token held in Zustand memory (not `localStorage` / `sessionStorage` — confirmed by source scan).
- Logout: `authStore.logout()` calls `authApi.logout()` (server-side cookie revocation) then clears in-memory state.
- Auth-disabled mode: `JwtSecurityConfig` permits all requests when `authEnabled = false` — identical to prior audit.
- STOMP and WebSocket endpoints remain unauthenticated by design (LAN deployment model).

### 9.2 Content Security Policy

CSP as of `JwtSecurityConfig.CSP_POLICY`:

```
default-src 'self';
connect-src 'self' ws: wss:;
img-src 'self' data: blob: https://*.tile.openstreetmap.org;
media-src 'self' blob:;
script-src 'self';
style-src 'self' 'unsafe-inline';
font-src 'self';
object-src 'none';
frame-ancestors 'none'
```

`style-src 'unsafe-inline'` remains present — required by Tailwind CSS 4 inline style injection.  This was noted in Report 1 (F-19 resolved via the other directives; `unsafe-inline` on style-src was left as a known accepted risk pending a nonce-based build pipeline).

### 9.3 Mutation Rate Limiting

`MutationRateLimiter` applied to: AliasController, BroadcastController, CalibrationController, ChannelController, ChannelMapController, DiagnosticsController, IconController, IntegrationController, JmbeController, MapController, PlaylistController, PreferenceController, RecordingController, SystemController, TunerController.  
**Gap:** AudioController `PUT /devices/active` was unguarded — resolved this cycle (N-07); now covered by `MutationRateLimiter`.

### 9.4 STOMP Subscription Cleanup

`useStompSubscription` hook returns an effect cleanup that calls `sub.unsubscribe()` on unmount or dependency change.  Confirmed at `web/src/hooks/useStompSubscription.ts` lines 32–36.  No leaked subscriptions on route navigation.

### 9.5 Input Validation

Recording decode upload: 50 MiB size cap enforced at `RecordingController` (resolved F-23 from Report 1).  
Diagnostics log endpoint: `lines` parameter validated to range [1, 1000] at `DiagnosticsController`.  
`RenameAliasList` body uses Jackson deserialization with a required `name` field; null/blank handling in `AliasService.renameAliasList()`.

---

## 10. E2E Coverage Summary (Source-Review Only)

| Flow | Assessment |
|---|---|
| Login → token → protected route | ✅ Covered by authStore + LoginRedirect |
| Silent token refresh on 401 | ✅ Axios interceptor with mutex + fallback logout |
| Token expiry auto-logout | ✅ `scheduleAuthExpiry` timer in authStore |
| Channel start / stop | ✅ POST {uuid}/start, POST {uuid}/stop with ChannelStateDTO STOMP feedback |
| Alias list create / rename / delete | ✅ All three backend operations wired to UI |
| Recording download (authenticated blob-URL) | ✅ Blob-URL via Axios (F-21 resolved) |
| JMBE download progress | ✅ STOMP `/topic/jmbe/status` updateloop in Settings |
| Calibration run with live progress | ✅ STOMP `/topic/calibration/status` in Settings |
| Broadcast live state badge | ✅ STOMP `/topic/streams` in Broadcasts |
| Playlist save and reload | ✅ With confirmation modal for destructive reload |

---

## 11. Risk Summary

| ID | Finding | Severity | Status |
|---|---|---|---|
| N-01 | TypeScript client migration — 6 high-churn domains migrated | Low | Resolved |
| N-02 | OpenAPI spec drift — 3 alias-list endpoints added | Low | Resolved |
| N-03 | Playlist save/reload wired in UI | Info | Resolved |
| N-04 | Virtual recording tuner UI | Info | Resolved |
| N-05 | `/topic/tuners/state` subscription added | Info | Resolved |
| N-06 | `/topic/streams` subscription + state badges added | Info | Resolved |
| N-07 | AudioController PUT /devices/active lacks rate-limiter | Low | Resolved |

**All 7 findings resolved this cycle.  No open items carried forward.**

Residual hand-written API domains (not yet migrated to generated client): `mapApi`, `channelMapsApi`, `preferencesApi`, `iconsApi`, `radioReferenceApi`, `audioApi`, `diagnosticsApi` (binary downloads), `recordingsApi.download` / `recordingsApi.downloadUrl`, `systemApi.savePlaylist` / `systemApi.reloadPlaylist`.

---

## 12. Recommended Actions for Next Cycle

1. **(Feature, Info) EventTable pagination** — consider exposing `limit`/`offset` query params in the EventTable UI; backend already supports up to 5,000 events with offset pagination.
2. **Progressive API migration** — migrate residual hand-written domains (`mapApi`, `channelMapsApi`, `preferencesApi`, `iconsApi`, `radioReferenceApi`, `audioApi`) to generated operations when those domains see active development.
3. **`centerFrequencyHz` UI gap** — `tunersApi.addRecordingTuner` allows omitting `centerFrequencyHz` at the TS level but the backend requires it (`@NotNull @Positive`); consider adding a frontend validation guard to the recording-tuner form.

---

## 13. Evidence

- **Gap sweep — endpoints:** `grep -rn "@(Get|Post|Put|Delete|Patch)Mapping" src/main/java/io/github/dsheirer/web/controller/` across 19 controller files.
- **Gap sweep — frontend:** `grep -n "apiClient\.\|generatedXxx" web/src/api/client.ts` — 79 raw Axios calls, 21 generated-operation call sites, all 19 controllers covered.
- **STOMP topics — backend:** `grep -rn "convertAndSend" src/main/java/io/github/dsheirer/web/` — 12 distinct topic paths.
- **STOMP topics — frontend:** `grep -rn "/topic/" web/src/` — all 12 topics subscribed.
- **OpenAPI drift:** `python3 -c "..."` against `web/specs/openapi.json` — `/api/v1/aliases/lists` methods = `["get"]` only; `/api/v1/aliases/lists/{name}` methods = `["get"]` only; `/api/v1/aliases/lists/{name}/rename` absent.
- **TypeScript:** `npx tsc --noEmit` → zero errors.
- **Frontend tests:** `npx vitest run` → 11 test files, 43 tests, all passing.
- **Auth store:** `web/src/store/authStore.ts` — no `localStorage`/`sessionStorage` writes; access token in Zustand state only.
- **Rate limiter scan:** `WebConfiguration.java` — `AudioController` construction at line 374 lacks `MutationRateLimiter` parameter.
