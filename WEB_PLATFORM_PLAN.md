# sdrtrunk Web Platform — Master Plan

## Goal

Embed Spring Boot into the existing sdrtrunk JVM to expose a versioned REST + WebSocket API and serve a React/TypeScript admin app — all from the same process. The result works both alongside the existing Swing UI and in headless server deployments with full feature parity for every non-desktop workflow: tuner control, channel/alias/playlist management, live call monitoring, audio streaming, spectral display, recordings, diagnostics, and RadioReference integration.

---

## Architecture

```
Browser (React)                         sdrtrunk JVM
┌───────────────────────┐         ┌──────────────────────────────────┐
│  React App            │         │  SDRTrunk (existing, unchanged)  │
│  ├─ Dashboard         │  REST   │  ├─ TunerManager                 │
│  ├─ Active Calls      │◄───────►│  ├─ PlaylistManager              │
│  ├─ Spectrum          │  HTTP   │  │   ├─ ChannelModel             │
│  ├─ Channels          │         │  │   ├─ AliasModel               │
│  ├─ Aliases           │  STOMP  │  │   ├─ BroadcastModel           │
│  ├─ Broadcasts        │◄───────►│  │   └─ ChannelMapModel          │
│  ├─ Recordings        │  WS     │  ├─ ChannelProcessingManager     │
│  ├─ Diagnostics       │         │  ├─ AudioStreamingManager        │
│  └─ Settings          │  Binary │  ├─ ResourceMonitor              │
│                       │ ◄──WS──►│  └─ DiagnosticMonitor            │
│  <canvas>             │         │                                  │
│  ├─ SpectrumCanvas    │  Binary │  Spring Boot (embedded library)  │
│  └─ WaterfallCanvas   │ ◄──WS──►│  ├─ REST Controllers             │
│                       │         │  ├─ Service Facades              │
│  <audio>              │  Chunked│  ├─ STOMP Broker                 │
│  └─ AudioPlayer       │◄──HTTP─►│  ├─ Binary WS Handlers           │
└───────────────────────┘  MP3    │  └─ Static File Serving          │
                                  └──────────────────────────────────┘
```

---

## Key Architectural Decisions

| Decision | Rationale |
|---|---|
| Spring Boot as **library**, not Gradle plugin | Preserves the existing `org.beryx.runtime` packaging pipeline |
| **Service facade layer** over existing managers | Decouples Spring controllers from JavaFX ObservableList threading; single place to handle `Platform.runLater` dispatch |
| **UUID backfill** on `Channel`, `Alias`, `ChannelMap`, `BroadcastConfiguration` | REST identity requires stable IDs — entities today have only list-position identity |
| STOMP/SockJS for text events, raw binary WS for audio/FFT | STOMP gives topic pub/sub; raw WS avoids Base64 overhead for continuous binary streams |
| **Chunked HTTP MP3** as primary audio transport | Works with native `<audio>` element without MSE complexity; binary WS as fallback |
| Canvas 2D (not WebGL) for spectrum | 1D line + 2D pixel ops are well-optimized in Canvas 2D; no shader complexity needed |
| Zustand + TanStack Query | Minimal boilerplate; TanStack Query handles REST caching/invalidation automatically |
| **OpenAPI spec + generated TS client** | Single source of truth for API shape; eliminates hand-maintained API clients |
| Playlist XML + prefs remain canonical | No new database; the web API routes writes through existing persistence |
| Single `admin` role | Single trusted operator model; last-write-wins is acceptable |

---

## 1. Spring Boot Embedding

### New package: `io.github.dsheirer.web`

### `WebServerManager.java`
- Accepts references to all core services at construction time
- Programmatically starts `SpringApplication` on a daemon thread using `ServiceBeanInitializer` — no static state
- Provides `start()` / `stop()` lifecycle
- In headless mode, calls `Platform.startup(() -> {})` to initialize the JavaFX toolkit without showing a window
- **Graceful degradation**: if Spring fails to start (port occupied, Tomcat init failure, classpath conflict), catches the exception, logs it clearly, and returns — sdrtrunk continues running in Swing-only mode without crashing. The web server being unavailable is never fatal.

### `ServiceBeanInitializer.java` (replaces static holder)
Implements `ApplicationContextInitializer<ConfigurableApplicationContext>`. Receives all service references via constructor and registers them as named singletons before the context refreshes:
```java
class ServiceBeanInitializer implements ApplicationContextInitializer<ConfigurableApplicationContext> {
    // all managers passed via constructor — no static fields
    @Override
    public void initialize(ConfigurableApplicationContext ctx) {
        DefaultListableBeanFactory bf = (DefaultListableBeanFactory) ctx.getBeanFactory();
        bf.registerSingleton("playlistManager", playlistManager);
        bf.registerSingleton("tunerManager", tunerManager);
        // ... all others
    }
}
// In WebServerManager.start():
SpringApplication app = new SpringApplication(WebConfiguration.class);
app.addInitializers(new ServiceBeanInitializer(playlistManager, tunerManager, ...));
app.run();
```
No static fields — integration tests can construct a fresh `ServiceBeanInitializer` with mocks and spin up isolated Spring contexts. `WebConfiguration` auto-wires registered singletons by name.

### `WebConfiguration.java`
- `@Configuration` — creates all service facade and controller beans
- Configures CORS: dev origin `localhost:5173`, production same-origin
- SPA fallback: non-API, non-WS, non-asset requests served `index.html`
- Server port from `WebServerPreference` (default `8080`)
- Binds to `0.0.0.0` by default (LAN-accessible); configurable

### `WebSocketConfiguration.java`
- Enables STOMP over SockJS at `/ws/stomp`
- Registers raw binary WebSocket handlers at `/ws/audio/**` and `/ws/spectrum/**`

### `WebServerPreference.java` — `io.github.dsheirer.preference.web`
```
enabled: boolean          (default: false in GUI mode, true in headless)
port: int                 (default: 8080)
bindAddress: String       (default: "0.0.0.0")
authEnabled: boolean      (default: true)
username: String          (default: "admin")
passwordHash: String      (bcrypt)
httpsEnabled: boolean     (default: false)
keystorePath: String
```
Added to `UserPreferences.java`.

### JavaFX Thread Safety

All mutations to JavaFX `ObservableList`-backed models go through the service facade's helper. Three important constraints:
- **Headless bypass**: in headless mode there is no FX scene graph requiring thread affinity, so `FxThreadHelper` invokes the callable directly on the calling thread, skipping `Platform.runLater` entirely.
- **Configurable timeout**: controlled by `WebServerPreference.fxDispatchTimeoutMs` (default `2000`ms). Avoids hanging Tomcat threads if the FX thread is blocked by a heavy playlist save or a UI modal in GUI mode.
- **Circuit breaker**: on timeout, a `FxThreadTimeoutException` is thrown. A `@ControllerAdvice` maps this to `503 Service Unavailable` with a `Retry-After` header — the REST layer fails fast instead of tying up the thread pool.

```java
// FxThreadHelper.java
public static <T> T runOnFxThread(Callable<T> callable, long timeoutMs) throws Exception {
    if (headless || Platform.isFxApplicationThread()) return callable.call();
    CompletableFuture<T> future = new CompletableFuture<>();
    Platform.runLater(() -> {
        try { future.complete(callable.call()); }
        catch (Exception e) { future.completeExceptionally(e); }
    });
    try {
        return future.get(timeoutMs, TimeUnit.MILLISECONDS);
    } catch (TimeoutException e) {
        future.cancel(false);
        throw new FxThreadTimeoutException("FX thread unresponsive after " + timeoutMs + "ms");
    }
}
```
`headless` is set once at startup from `WebServerManager` and passed in at construction time.

### `SDRTrunk.java` modifications
- After `mPlaylistManager.init()`: construct and start `WebServerManager`
- Auto-start in headless mode; controlled by `WebServerPreference.enabled` in GUI mode
- `processShutdown()`: call `mWebServerManager.stop()`

### `build.gradle` additions
```groovy
// Spring Boot as library only — no bootJar/bootRun
implementation 'org.springframework.boot:spring-boot-starter-web:3.4.3'
implementation 'org.springframework.boot:spring-boot-starter-websocket:3.4.3'
implementation 'org.springframework.boot:spring-boot-starter-security:3.4.3'
implementation 'org.springdoc:springdoc-openapi-starter-webmvc-ui:2.8.x' // OpenAPI
// jjwt for stateless API token auth
implementation 'io.jsonwebtoken:jjwt-api:0.12.6'
runtimeOnly    'io.jsonwebtoken:jjwt-impl:0.12.6'
runtimeOnly    'io.jsonwebtoken:jjwt-jackson:0.12.6'

// java.naming required by embedded Tomcat
application { applicationDefaultJvmArgs += ['--add-modules', 'java.naming'] }
```

---

## 2. UUID Backfill

`Channel`, `Alias`, `ChannelMap`, and `BroadcastConfiguration` each gain a new field:
```java
@JacksonXmlProperty(isAttribute = true)
private String id; // UUID, auto-generated if absent on load
```

`PlaylistManager` backfills `UUID.randomUUID().toString()` for any entity loaded without an `id` and **writes the playlist immediately after backfill completes**. Deferring to the next normal save creates a crash window: if sdrtrunk exits before any user action, new UUIDs are generated on the next launch and any external reference (browser session, automation script, bookmark) silently holds a stale ID. A one-time migration write is the correct behaviour — users won't notice it, but stale UUID references will definitely be noticed. The write is guarded: it only fires when at least one entity was actually missing an `id`; clean playlists do not get an extra write.

---

## 3. Service Facades

Package: `io.github.dsheirer.web.service`

Each facade owns all thread dispatch, validation, and mapping between the REST layer and the existing domain model. Controllers never touch `ObservableList` directly.

| Facade | Backed by |
|---|---|
| `ChannelService` | `ChannelModel`, `ChannelProcessingManager` |
| `TunerService` | `TunerManager`, `DiscoveredTunerModel` |
| `AliasService` | `AliasModel`, `PlaylistManager` |
| `ChannelMapService` | `ChannelMapModel`, `PlaylistManager` |
| `BroadcastService` | `BroadcastModel`, `AudioStreamingManager` |
| `PreferenceService` | `UserPreferences` |
| `CallService` | `ChannelProcessingManager` (event history) |
| `RecordingService` | `AudioRecordingManager` (file list + metadata) |
| `DiagnosticsService` | `DiagnosticMonitor`, `ResourceMonitor` |
| `IntegrationService` | `RadioReferenceService` |
| `SystemService` | `ResourceMonitor`, version info, uptime |

---

## 4. REST API — `/api/v1`

All endpoints return `application/json`. `401` if auth is enabled and token is missing/invalid. OpenAPI spec auto-generated at `/api/v1/openapi.json` (Swagger UI at `/api/v1/swagger-ui`).

**Error envelope**: all error responses use Spring Boot's `ProblemDetail` (RFC 9457). A single `@ControllerAdvice` maps known exceptions: `FxThreadTimeoutException → 503`, `EntityNotFoundException → 404`, validation failures → `422`. Since `ProblemDetail` is declared in the OpenAPI spec, the generated TypeScript client gets fully typed error shapes for free.

**Rate limiting**: mutation endpoints (`POST`, `PUT`, `DELETE`, tuner retune/gain) are protected by an in-process token bucket — configurable requests/second per IP address in `WebServerPreference.mutationRateLimitRps` (default: 10 req/s). Guards against accidental hammering on the `0.0.0.0` bind even with auth enabled. Read-only `GET` endpoints are not rate-limited.

### Auth — `AuthController`
| Method | Path | Description |
|---|---|---|
| POST | `/auth/login` | Username + password → JWT access token + httpOnly refresh cookie |
| POST | `/auth/refresh` | Refresh cookie → new access token |
| POST | `/auth/logout` | Clears refresh cookie |

### Channels — `ChannelController`
| Method | Path | Description |
|---|---|---|
| GET | `/channels` | List all channels (`?system=`, `?site=`, `?active=`) |
| GET | `/channels/active` | Active processing channels only |
| GET | `/channels/{id}` | Single channel |
| POST | `/channels` | Create channel (dispatched on FX thread) |
| PUT | `/channels/{id}` | Update channel |
| DELETE | `/channels/{id}` | Delete channel |
| POST | `/channels/{id}/start` | `ChannelProcessingManager.startProcessing()` |
| POST | `/channels/{id}/stop` | `ChannelProcessingManager.stopProcessing()` |
| GET | `/channels/{id}/events` | Decode event history (last 200) |
| GET | `/channels/{id}/messages` | Message history (last 200) |
| GET | `/channels/{id}/metadata` | Runtime identifiers + state |

### Tuners — `TunerController`
| Method | Path | Description |
|---|---|---|
| GET | `/tuners` | All discovered tuners |
| GET | `/tuners/{id}` | Tuner detail |
| PUT | `/tuners/{id}/frequency` | Retune |
| PUT | `/tuners/{id}/gain` | Set gain |
| PUT | `/tuners/{id}/enabled` | Enable/disable |

### Aliases — `AliasController`
| Method | Path | Description |
|---|---|---|
| GET | `/aliases/lists` | All alias list names |
| GET | `/aliases/lists/{name}` | All aliases in a list |
| POST | `/aliases/lists/{name}/rename` | Rename list |
| DELETE | `/aliases/lists/{name}` | Delete list |
| POST | `/aliases` | Create alias |
| PUT | `/aliases/{id}` | Update alias |
| DELETE | `/aliases/{id}` | Delete alias |

### Channel Maps — `ChannelMapController`
| Method | Path | Description |
|---|---|---|
| GET | `/channel-maps` | All channel maps |
| GET | `/channel-maps/{id}` | Single channel map |
| POST | `/channel-maps` | Create |
| PUT | `/channel-maps/{id}` | Update |
| DELETE | `/channel-maps/{id}` | Delete |

> Path uses `{id}` (UUID) consistently — channel map names may contain slashes, spaces, or URL-special characters that break REST routing.

### Broadcasts — `BroadcastController`
| Method | Path | Description |
|---|---|---|
| GET | `/broadcasts` | All broadcast configs |
| GET | `/broadcasts/types` | Supported server types |
| POST | `/broadcasts` | Create config |
| PUT | `/broadcasts/{id}` | Update config |
| DELETE | `/broadcasts/{id}` | Delete config |
| GET | `/broadcasts/{id}/status` | Live broadcaster state |
| POST | `/broadcasts/{id}/start` | Start stream |
| POST | `/broadcasts/{id}/stop` | Stop stream |

### Events — `EventController`
| Method | Path | Description |
|---|---|---|
| GET | `/events` | Aggregated events (`?channel=`, `?protocol=`, `?type=`, `?since=`) |

### Recordings — `RecordingController`
| Method | Path | Description |
|---|---|---|
| GET | `/recordings` | List completed recordings (`?channel=`, `?since=`, `?limit=`) |
| GET | `/recordings/{id}` | Recording metadata |
| GET | `/recordings/{id}/download` | Download audio file |
| DELETE | `/recordings/{id}` | Delete recording |

### Audio — `AudioController`

Audio is fanned out simultaneously via `Broadcaster<AudioSegment>` — all targets below can run in parallel without interfering with each other. Each consumer must correctly increment/decrement `AudioSegment.mConsumerCount`.

```
AudioSegment (Broadcaster)
  ├── AudioPlaybackManager  →  physical soundcard  (existing)
  ├── AudioPlaybackManager  →  virtual audio cable  (existing — select virtual device)
  ├── WebAudioService       →  browser (HTTP MP3 / binary WS)  (new)
  └── AudioRecordingManager →  disk  (existing)
```

| Method | Path | Description |
|---|---|---|
| GET | `/audio/stream/{channelId}` | Chunked HTTP MP3 (works in `<audio src="">`) |
| GET | `/audio/stream/all` | Priority-mixed stream of all active channels |
| GET | `/audio/devices` | List all Java Sound output devices (physical + virtual) |
| GET | `/audio/devices/active` | Currently selected output device |
| PUT | `/audio/devices/active` | Switch active output device (dispatched on FX thread) |

**Virtual audio cable support**: On Linux (PulseAudio/PipeWire), Windows (VB-Cable), or macOS (BlackHole), virtual devices appear as standard Java Sound outputs. Selecting one via `PUT /audio/devices/active` lets any other program subscribed to that virtual sink receive sdrtrunk's decoded audio — no change to the web streaming path required.

### System — `SystemController`
| Method | Path | Description |
|---|---|---|
| GET | `/system/status` | Combined status snapshot |
| GET | `/system/resources` | CPU, heap, disk, thread count |
| GET | `/system/info` | Version, uptime, OS, JVM |
| POST | `/system/playlist/reload` | Force reload from disk |
| POST | `/system/playlist/save` | Force save to disk |

### Preferences — `PreferenceController`
| Method | Path | Description |
|---|---|---|
| GET | `/preferences/{category}` | Get preference category |
| PUT | `/preferences/{category}` | Update preference category |

### Diagnostics — `DiagnosticsController`
| Method | Path | Description |
|---|---|---|
| GET | `/diagnostics` | Current diagnostic state |
| GET | `/logs` | Recent log entries (`?level=`, `?since=`, `?limit=`) |

### Integrations — `IntegrationController`
| Method | Path | Description |
|---|---|---|
| POST | `/integrations/radioreference/login` | Authenticate with RadioReference |
| GET | `/integrations/radioreference/systems` | Browse systems |
| POST | `/integrations/radioreference/import` | Import channels/aliases |

---

## 5. WebSocket — Real-Time Layer

### STOMP over SockJS — `/ws/stomp`
Text/JSON topics for all app-state events.

> **Why STOMP and not plain WebSocket or SSE?** STOMP gives topic-based pub/sub with a simple subscription model that maps cleanly onto the multiple event classes here (channels, calls, tuners, system). It is also the natural choice when using Spring Boot, which has first-class STOMP broker support. The trade-off is that STOMP is a messaging commitment — once clients are built against topics, the subscription model is sticky. Plain WS or SSE would be leaner but would require a custom routing layer to get the same fan-out behaviour. Accepted.

| Topic | Payload | Trigger |
|---|---|---|
| `/topic/channels/state` | `ChannelStateDTO` | Channel start/stop/traffic |
| `/topic/events` | `DecodeEventDTO` | Any decode event on any channel |
| `/topic/events/{channelId}` | `DecodeEventDTO` | Per-channel decode events |
| `/topic/calls` | `CallDTO` | `call.started`, `call.updated`, `call.ended` |
| `/topic/tuners/state` | `TunerStateDTO` | Tuner discovery/status change |
| `/topic/system/status` | `SystemStatusDTO` | Every 2 seconds |
| `/topic/recordings` | `RecordingDTO` | New completed recording |
| `/topic/streams` | `BroadcastStateDTO` | Stream connect/disconnect |

### Binary WebSocket — raw frames

| Path | Format | Description |
|---|---|---|
| `/ws/audio/{channelId}` | MP3 frames | Live audio for channel |
| `/ws/audio/all` | MP3 frames | Priority-mixed audio |
| `/ws/spectrum/{tunerId}` | Binary frame (see below) | FFT + waterfall data |

**Spectrum binary frame format:**
```
[timestamp: uint32 BE][centerFreq: int64 BE][bandwidth: uint32 BE]
[fftSize: uint16 BE][dB values: int16 BE × fftSize]
```
`centerFreq` is `int64` (8 bytes) — `uint32` overflows at 4.29 GHz and several supported SDRs (HackRF One, Airspy HF+) already operate above that ceiling. `bandwidth` stays `uint32` (no SDR has multi-GHz instantaneous bandwidth). ~160 KB/s per tuner at 20 fps. Frame rate is client-requested via JSON control message on the same socket. Unregisters pipeline when no clients are connected (reference counting per tuner).

### Bridge Services

**`WebEventBridgeService`** — implements `Listener<IDecodeEvent>` + `Listener<ChannelEvent>`
- Registered on `ChannelProcessingManager`
- Converts to DTOs and publishes via `SimpMessagingTemplate`
- **Per-topic configurable batch windows**: `/topic/calls` flushes **immediately** — call-start latency matters for dispatch; `/topic/events` and `/topic/system/status` use a configurable window (default 100ms, tunable via `WebServerPreference.eventBatchMs`). High-priority topics must not be held behind low-priority batching.

**`WebAudioService`** — implements `Listener<AudioSegment>`
- Reuses existing `MP3AudioConverter` for encoding
- Sends binary MP3 frames to subscribed WebSocket sessions
- **Critical**: properly increments/decrements `AudioSegment.mConsumerCount` to prevent memory leaks
- **Abnormal disconnect handling**: implements `WebSocketHandler.afterConnectionClosed()` to guarantee `mConsumerCount` decrement on browser crash, network drop, or mid-stream tab kill. Without this, a closed session leaves the count permanently elevated and the segment is never freed.
- **Silence keepalive**: emits a silent MP3 frame every 5 seconds into active streams. P25/DMR channels go quiet for minutes; browsers and proxies kill idle chunked connections after 30–60 seconds without this.
- **Periodic audit**: a `@Scheduled` task every 30 seconds reconciles registered `AudioSegment` consumers against live WebSocket sessions. Orphaned registrations are cleaned and logged as warnings.

**`WebSpectralService`** — implements `DFTResultsListener`
- Creates `ComplexDftProcessor` per tuner on first client subscription
- Taps `TunerController.mNativeBufferBroadcaster`
- Tears down processor when last client disconnects (reference counting)

---

## 6. DTOs

Package: `io.github.dsheirer.web.dto`

| DTO | Key fields |
|---|---|
| `ChannelDTO` | `id`, `name`, `system`, `site`, `aliasListName`, `decoderType`, `frequency`, `enabled`, `processing` |
| `ChannelMetadataDTO` | `channelId`, `state`, `fromIdentifier`, `toIdentifier`, `protocol`, `frequency` |
| `TunerDTO` | `id`, `type`, `name`, `centerFrequency`, `sampleRate`, `enabled`, `errorPpm`, `gain` |
| `AliasDTO` | `id`, `name`, `listName`, `color`, `priority`, `recordable`, `streamable`, `identifiers`, `actions` |
| `AliasListDTO` | `name`, `aliases` |
| `DecodeEventDTO` | `channelId`, `timestamp`, `type`, `protocol`, `fromId`, `toId`, `description`, `duration` |
| `CallDTO` | `callId`, `channelId`, `startTime`, `endTime`, `fromId`, `toId`, `encrypted`, `state` |
| `BroadcastConfigDTO` | `id`, `name`, `type`, `host`, `port`, `mountpoint`, `enabled`, `streaming` |
| `RecordingDTO` | `id`, `channelId`, `startTime`, `duration`, `filePath`, `sizeBytes` |
| `SystemStatusDTO` | `uptime`, `cpuPercent`, `heapUsedMb`, `heapTotalMb`, `threadCount`, `activeChannels`, `activeTuners` |
| `ChannelMapDTO` | `id`, `name`, `entries` (frequency → name) |

---

## 7. React Frontend — `web/`

### Tech Stack
- **React 19** + **TypeScript 5** (strict)
- **Vite 6**
- **React Router 7**
- **TanStack Query v5** — REST data fetching, caching, invalidation
- **Zustand** — WebSocket event state, UI state (theme, audio player)
- **Tailwind CSS 4** + **shadcn/ui** — data-dense dashboard components
- **`@stomp/stompjs`** — STOMP over SockJS
- **Axios** — REST client with JWT interceptor + silent refresh
- **Canvas 2D** — spectrum + waterfall (bypasses React state for 20fps)
- **Web Audio API** + native `<audio>` — audio playback
- **openapi-typescript-codegen** — auto-generated API client from OpenAPI spec (pin the **exact version** in `package.json` and in CI — minor version bumps have historically produced breaking output changes)

### Security
- JWT access token stored **in memory only** (module-level variable)
- Refresh token delivered as `httpOnly; SameSite=Strict` cookie — invisible to JS
- No credentials in `localStorage` or `sessionStorage`

### Directory
```
web/
  package.json
  vite.config.ts          # proxy /api and /ws to :8080 in dev
  tsconfig.json
  index.html
  src/
    main.tsx
    App.tsx               # Router + QueryClient + auth guard
    api/                  # Generated + hand-written clients
      client.ts           # Axios instance, JWT inject, refresh logic
      generated/          # Auto-generated from /api/v1/openapi.json
    hooks/
      useStompClient.ts   # STOMP connection singleton + subscription
      useAudioStream.ts   # Chunked HTTP or binary WS audio
      useSpectralData.ts  # Binary WS FFT frames → Float32Array
      useLiveEvents.ts    # STOMP /topic/events subscription
      useChannelState.ts  # STOMP /topic/channels/state subscription
      useSystemStatus.ts  # STOMP /topic/system/status subscription
    stores/
      authStore.ts        # JWT access token (in-memory), login state
      audioStore.ts       # Active channel, volume, muted
      eventStore.ts       # Rolling call/event log (Zustand, not React state)
      uiStore.ts          # Theme, sidebar collapsed
    components/
      layout/
        AppShell.tsx
        Sidebar.tsx
        Header.tsx
      dashboard/
        Dashboard.tsx
        SystemSummary.tsx
        ActiveChannels.tsx
        RecentEvents.tsx
      monitoring/
        NowPlaying.tsx    # Live call cards, click-to-listen
        CallCard.tsx
        EventFeed.tsx
        EventTable.tsx    # Filterable full event log
      audio/
        AudioPlayer.tsx   # Persistent bottom bar
        AudioEngine.ts    # Web Audio API wrapper
      spectrum/
        SpectrumView.tsx
        SpectrumCanvas.tsx    # requestAnimationFrame, canvas ref, bypasses React
        WaterfallCanvas.tsx   # Scrolling ImageData buffer, putImageData
        SpectrumControls.tsx
      channels/
        ChannelList.tsx
        ChannelDetail.tsx
        ChannelEditor.tsx
      aliases/
        AliasListManager.tsx
        AliasEditor.tsx
        AliasTable.tsx
      broadcasts/
        BroadcastList.tsx
        BroadcastEditor.tsx
      recordings/
        RecordingList.tsx
        RecordingPlayer.tsx
      tuners/
        TunerList.tsx
        TunerDetail.tsx
      diagnostics/
        DiagnosticsPage.tsx
        LogViewer.tsx
      settings/
        WebServerSettings.tsx
        RecordingSettings.tsx
        DecoderSettings.tsx
      common/
        DataTable.tsx
        StatusBadge.tsx
        ConfirmDialog.tsx
        ErrorBoundary.tsx
    types/                # TypeScript interfaces (match DTOs exactly)
    utils/
      format.ts           # Frequency, duration, timestamp formatting
      constants.ts        # API base URL, WS URLs
```

### Routes
| Path | Component | Description |
|---|---|---|
| `/` | → `/dashboard` | Redirect |
| `/dashboard` | `Dashboard` | System health, active channels, recent events |
| `/monitoring` | `NowPlaying` | Live call feed, click-to-listen |
| `/monitoring/events` | `EventTable` | Full filterable event table |
| `/spectrum` | `SpectrumView` | FFT + waterfall, tuner selector |
| `/spectrum/:tunerId` | `SpectrumView` | Specific tuner |
| `/channels` | `ChannelList` | Channel CRUD |
| `/channels/:id` | `ChannelDetail` | Detail + events + messages |
| `/channels/:id/edit` | `ChannelEditor` | Edit form |
| `/tuners` | `TunerList` | Tuner management |
| `/aliases` | `AliasListManager` | Alias list + alias CRUD |
| `/broadcasts` | `BroadcastList` | Broadcast config management |
| `/recordings` | `RecordingList` | Recording library |
| `/diagnostics` | `DiagnosticsPage` | Diagnostic state + log viewer |
| `/settings` | `SettingsPage` | Preferences |
| `/login` | `LoginPage` | Auth (shown when unauthenticated) |

### Component Notes

**`SpectrumCanvas` / `WaterfallCanvas`**: Write directly to canvas via `useRef` inside `requestAnimationFrame` — never go through React state. Waterfall uses scrolling `ImageData` with `putImageData` for efficient row-by-row updates.

**`NowPlaying`**: Batches 100ms of WebSocket events before a single Zustand `set()` call — avoids per-event React re-renders.

**`AudioPlayer`**: Rendered once in `AppShell` outside the route outlet. Primary transport: `<audio src="/api/v1/audio/stream/{channelId}">`. Activates only after first user gesture to satisfy browser autoplay policy. Keepalive silence frames from `WebAudioService` keep the chunked connection alive through quiet periods; `AudioEngine.ts` additionally implements reconnect-on-close with exponential backoff for cases where a proxy enforces a hard timeout regardless.

---

## 8. Build Integration

### Gradle
```groovy
task buildFrontend(type: Exec) {
    workingDir 'web'
    commandLine 'npm', 'run', 'build'
    inputs.dir('web/src')
    inputs.file('web/package.json')
    outputs.dir('web/dist')
}

task copyFrontend(type: Copy, dependsOn: 'buildFrontend') {
    from 'web/dist'
    into 'src/main/resources/static'
}

processResources.dependsOn copyFrontend
```

### Dev workflow
```bash
# Terminal 1 — sdrtrunk with embedded Spring Boot on :8080
./gradlew run

# Terminal 2 — Vite dev server on :5173, proxies API/WS to :8080
cd web && npm run dev

# Regenerate API types after backend changes
cd web && npm run generate-api   # hits /api/v1/openapi.json
```

`vite.config.ts` proxy:
```ts
proxy: {
  '/api': 'http://localhost:8080',
  '/ws':  { target: 'ws://localhost:8080', ws: true }
}
```

---

## 9. Implementation Phases

### Phase 1 — Foundation
Spring Boot starts on daemon thread. Basic read-only REST (`/system/status`, `/channels`, `/tuners`). React shell with routing, dashboard skeleton.

**Auth scope for Phase 1**: Ship with **optional HTTP Basic auth** — a single `admin` username with the password **always stored as a bcrypt hash** in `WebServerPreference.passwordHash` (never plaintext, even in Phase 1). On first launch with no password configured, generate a random 16-character password, print it once to stdout/log, and store the bcrypt hash immediately. All comparisons go through `BCryptPasswordEncoder.matches()`. The full JWT access token + httpOnly refresh cookie design is the target and is already specified above — it should not block the first milestone. Upgrade to JWT in Phase 7.

**New**: `WebServerManager`, `ServiceRegistry`, `WebConfiguration`, `WebSocketConfiguration`, `WebServerPreference`, scaffold `web/`  
**Modified**: `SDRTrunk.java`, `build.gradle`, `UserPreferences.java`  
**Verify**: `curl -u admin:password :8080/api/v1/system/status` returns JSON; `GET /api/v1/channels` returns channel list

### Phase 2 — UUID Backfill + Full CRUD
Backfill IDs on `Channel`, `Alias`, `ChannelMap`, `BroadcastConfiguration`. Complete service facades. Full CRUD REST for all entities. React pages: Channels, Aliases, Broadcasts, Channel Maps, Settings.

**Verify**: Create/edit/delete channel via REST; open sdrtrunk Swing UI and see change reflected immediately

### Phase 3 — Real-Time Events
STOMP WebSocket bridge services. Dashboard live updates. NowPlaying monitoring page.

**Verify**: Open browser, subscribe STOMP, start a channel in Swing UI, see event arrive in browser within 200ms

### Phase 4 — Audio Streaming
`WebAudioService` with `AudioSegment` consumer count management. Chunked HTTP MP3 endpoints. `AudioPlayer` component in frontend. `GET /audio/devices` + `PUT /audio/devices/active` for remote output device switching (enables virtual cable routing to other programs).

**Verify**: Click an active call in NowPlaying, hear audio in browser tab  
**Verify**: Switch output device to a virtual cable via API; confirm another program on the same machine receives the audio

### Phase 5 — Spectral Display
`WebSpectralService` binary WebSocket. `SpectrumCanvas` + `WaterfallCanvas` with `requestAnimationFrame`. Per-tuner lifecycle with reference counting. Placed here deliberately — the DFT pipeline integration, binary WS frame rate tuning, and `int64` frame format carry real integration risk. Discovering that risk early while momentum is high is better than discovering it after a comfortable Phase 5 lulls the team into confidence.

**Verify**: Open /spectrum, see live FFT updating at 20fps; close tab, confirm `ComplexDftProcessor` is unregistered

### Phase 6 — Recordings + Diagnostics
`RecordingController` + `RecordingList`/`RecordingPlayer` in frontend. `DiagnosticsPage` + `LogViewer`. Lower integration risk than spectrum; slots in confidently once the binary WS path is proven.

**Verify**: Completed recording appears in browser; download plays correctly  
**Verify**: Diagnostics page shows current resource state and log tail

### Phase 7 — Integrations + Polish
RadioReference integration endpoints. HTTPS option. Reverse-proxy base-path support. Browser notifications for calls. Keyboard shortcuts. Responsive design. Dark/light theme toggle. E2E tests.

---

## 10. Files to Create/Modify

### Modify
| File | Change |
|---|---|
| `src/main/java/io/github/dsheirer/gui/SDRTrunk.java` | Start `WebServerManager` after `mPlaylistManager.init()`; stop on shutdown |
| `build.gradle` | Spring Boot deps, `java.naming` module, frontend build tasks |
| `src/main/java/io/github/dsheirer/preference/UserPreferences.java` | Add `WebServerPreference` |
| `src/main/java/io/github/dsheirer/controller/channel/Channel.java` | Add `id` UUID field |
| `src/main/java/io/github/dsheirer/alias/Alias.java` | Add `id` UUID field |
| `src/main/java/io/github/dsheirer/audio/broadcast/BroadcastConfiguration.java` | Add `id` UUID field |
| `src/main/java/io/github/dsheirer/playlist/PlaylistManager.java` | UUID backfill on load |

### Create (Java)
| File | Purpose |
|---|---|
| `…/web/WebServerManager.java` | Spring Boot lifecycle, daemon thread |
| `…/web/ServiceRegistry.java` | Static holder for existing service references |
| `…/web/WebConfiguration.java` | Bean wiring, CORS, SPA fallback |
| `…/web/WebSocketConfiguration.java` | STOMP + binary WS |
| `…/web/FxThreadHelper.java` | `runOnFxThread()` utility |
| `…/web/controller/*.java` | 11 REST controllers |
| `…/web/dto/*.java` | ~14 DTO classes |
| `…/web/service/*.java` | 10 service facades |
| `…/web/bridge/WebEventBridgeService.java` | Decode event → STOMP |
| `…/web/bridge/WebAudioService.java` | AudioSegment → binary WS |
| `…/web/bridge/WebSpectralService.java` | FFT → binary WS |
| `…/preference/web/WebServerPreference.java` | Web server preferences |

### Create (Frontend)
| Path | Purpose |
|---|---|
| `web/` | Entire React/TypeScript application |

---

## 11. Test Plan

| Phase | Test |
|---|---|
| 1 | `GET /api/v1/system/status` returns JSON; HTTP Basic auth works |
| 2 | CRUD operations update playlist XML; UUIDs persisted on next normal save |
| 2 | Start/stop channel via REST; Swing UI reflects state change |
| 3 | STOMP decode events arrive in browser within 200ms of radio activity |
| 4 | Click active call → hear audio; `mConsumerCount` returns to 0 after close |
| 5 | FFT frames arrive at 20fps; closing browser tab unregisters processor |
| 6 | Completed recording downloadable; diagnostics page shows current state |
| 7 | JWT login required with auth enabled; works behind reverse proxy with base path |

**Unit tests**: DTO mappers, UUID backfill, service facade mutations against fixture XML  
**Frontend E2E**: Login → dashboard updates → channel start/stop → live call playback → recording download
