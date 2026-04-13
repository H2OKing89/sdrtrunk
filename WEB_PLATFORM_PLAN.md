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
- Binds to `127.0.0.1` by default; `0.0.0.0` remains available as an explicit opt-in for LAN access

### `WebSocketConfiguration.java`
- Enables STOMP over SockJS at `/ws/stomp`
- Registers raw binary WebSocket handlers at `/ws/audio/**` and `/ws/spectrum/**`

### `WebServerPreference.java` — `io.github.dsheirer.preference.web`
```
enabled: boolean          (default: false in GUI mode, true in headless)
port: int                 (default: 8080)
bindAddress: String       (default: "127.0.0.1")
authEnabled: boolean      (default: true)
username: String          (default: "admin")
passwordHash: String      (bcrypt)
httpsEnabled: boolean     (default: false)
keystorePath: String
```
Added to `UserPreferences.java`.

### JavaFX Thread Safety

All mutations to JavaFX `ObservableList`-backed models go through the service facade's helper. Three important constraints:
- **Headless bypass**: in headless mode there is no FX scene graph requiring thread affinity, so `FxThreadHelper` invokes the runnable directly on the calling thread, skipping `Platform.runLater` entirely.
- **Configurable timeout**: controlled by `WebServerPreference.fxDispatchTimeoutMs` (default `2000`ms). Avoids hanging Tomcat threads if the FX thread is blocked by a heavy playlist save or a UI modal in GUI mode.
- **Circuit breaker**: on timeout, `FxThreadHelper` throws a runtime timeout exception (`"Timed out waiting for FX thread dispatch"`) so the request fails fast instead of tying up the thread pool.

```java
// FxThreadHelper.java (implemented shape)
public static void runOnFxThread(Runnable task)
{
  if(Platform.isFxApplicationThread())
  {
    task.run();
    return;
  }

  CountDownLatch latch = new CountDownLatch(1);
  AtomicReference<Throwable> taskError = new AtomicReference<>();

  try
  {
    Platform.runLater(() -> {
      try { task.run(); }
      catch(Throwable t) { taskError.set(t); }
      finally { latch.countDown(); }
    });
  }
  catch(IllegalStateException e)
  {
    // Headless/no-FX-toolkit fallback: run inline on the caller thread.
    task.run();
    return;
  }

  try
  {
    if(!latch.await(timeoutSeconds, TimeUnit.SECONDS))
    {
      throw new RuntimeException("Timed out waiting for FX thread dispatch");
    }
  }
  catch(InterruptedException e)
  {
    Thread.currentThread().interrupt();
    throw new RuntimeException("Interrupted waiting for FX thread dispatch", e);
  }

  if(taskError.get() != null)
  {
    throw new RuntimeException(taskError.get());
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
implementation 'org.springdoc:springdoc-openapi-starter-webmvc-ui:2.8.16' // OpenAPI
// jjwt for stateless API token auth
implementation 'io.jsonwebtoken:jjwt-api:0.12.6'
runtimeOnly    'io.jsonwebtoken:jjwt-impl:0.12.6'
runtimeOnly    'io.jsonwebtoken:jjwt-jackson:0.12.6'

// java.naming required by embedded Tomcat
application { applicationDefaultJvmArgs += ['--add-modules=java.naming'] }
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
| `PlaylistService` | `PlaylistManager` — playlist file list, active playlist switching, clone, create, delete |
| `IconService` | Icon directory — list PNG icons, upload, delete, set default |
| `JmbeService` | JMBE `.jar` path, installed version detection, async download/build trigger |
| `CalibrationService` | `CalibrationManager`, `VectorCalibrationPreference` — status, reset, async run, progress |

---

## 4. REST API — `/api/v1`

All endpoints return `application/json`. `401` if auth is enabled and token is missing/invalid. OpenAPI spec auto-generated at `/api/v1/openapi.json` (Swagger UI at `/api/v1/swagger-ui`).

**Error envelope**: all error responses use Spring Boot's `ProblemDetail` (RFC 9457). A single `@ControllerAdvice` maps known exceptions: `FxThreadTimeoutException → 503`, `EntityNotFoundException → 404`, validation failures → `422`. Since `ProblemDetail` is declared in the OpenAPI spec, the generated TypeScript client gets fully typed error shapes for free.

**Rate limiting**: mutation endpoints (`POST`, `PUT`, `DELETE`, tuner retune/gain) plus expensive on-demand auth and report-generation paths (`/auth/token`, `/auth/refresh`, `/auth/query-token`, `/auth/logout`, `/diagnostics/reports/*`, `POST /recordings/decode`) are protected by an in-process token bucket — configurable requests/second per IP address in `WebServerPreference.mutationRateLimitRps` (default: 10 req/s). Guards against accidental hammering when operators explicitly widen the bind address to `0.0.0.0`, even with auth enabled. Most read-only `GET` endpoints remain unthrottled.

### Auth — `AuthController`
| Method | Path | Description |
|---|---|---|
| POST | `/auth/token` | Username + password → JWT access token + `httpOnly` refresh cookie |
| POST | `/auth/refresh` | Refresh cookie → new access token |
| POST | `/auth/query-token` | Short-lived query token for headerless media clients (for example native `<audio src>` fallback) |
| POST | `/auth/logout` | Clears refresh cookie |

### Channels — `ChannelController`
| Method | Path | Description |
|---|---|---|
| GET | `/channels` | List all channels (`?system=`, `?site=`, `?active=`) |
| GET | `/channels/active` | Active processing channels only |
| GET | `/channels/{id}` | Single channel |
| GET | `/channels/type-options` | Supported decoder, auxiliary decoder, recorder, and event-log names for channel editors so the web UI stays aligned with backend enums |
| GET | `/channels/decoder-defaults/{decoderType}` | Decoder-specific default configuration map used to hydrate the web channel editor without hardcoding defaults in the client |
| POST | `/channels` | Create channel (dispatched on FX thread) |
| PUT | `/channels/{id}` | Update channel |
| DELETE | `/channels/{id}` | Delete channel |
| POST | `/channels/{id}/start` | `ChannelProcessingManager.startProcessing()` |
| POST | `/channels/{id}/stop` | `ChannelProcessingManager.stopProcessing()` |
| GET | `/channels/{id}/events` | Decode event history (last 200) |
| GET | `/channels/{id}/messages` | Message history (last 200) |
| GET | `/channels/{id}/metadata` | Runtime identifiers + state |

> **Channel configuration depth**: `ChannelDTO` includes an `autoStart` boolean (replicates the Swing auto-start flag), a `decoderConfig` map, an `auxiliaryDecoders` list, and first-class `recordingTypes` / `eventLogTypes` objects. Explicit decoder fields must be schema-documented in OpenAPI so the generated client can render type-specific forms: `channelRotationDelayMs`, `ignoreDataCalls`, `callTimeoutMs`, `trafficChannelPoolSize`, `p25p1ModulationType` (`C4FM`/`LSM`), and `dmrTimeslotFrequencies` (`logicalChannelNumber -> frequency`). `auxiliaryDecoders` is not just a string list; it is `[{ type, config }]` for FLEETSYNC, MDC-1200, LJ1200, and TAIT1200. `recordingTypes` exposes booleans for `AUDIO`, `BASEBAND_IQ`, `DEMODULATED_BITS`, `MBE_FRAMES`, and traffic-channel variants. `eventLogTypes` exposes booleans for decoded messages, call events, and traffic-channel variants. The full field set per `decoderType` is schema-documented in the OpenAPI spec.

### Tuners — `TunerController`
| Method | Path | Description |
|---|---|---|
| GET | `/tuners` | All discovered tuners |
| GET | `/tuners/{id}` | Tuner detail |
| PUT | `/tuners/{id}` | Update full tuner configuration (sample rate, PPM, hardware-specific controls) |
| PUT | `/tuners/{id}/frequency` | Retune |
| PUT | `/tuners/{id}/gain` | Set gain |
| PUT | `/tuners/{id}/enabled` | Enable/disable |
| POST | `/tuners/recording` | Add an I/Q recording file as a virtual tuner (body: `{ "filePath": "..." }`) |
| DELETE | `/tuners/{id}` | Remove a virtual recording tuner — hardware tuners cannot be removed |

> **Hardware-specific tuner controls**: `TunerDTO` exposes optional fields only when supported by the underlying device: `biasTEnabled`, `antennaPort`, `agcMode`, `lnaGain`, `ifGain`, `mixerGain`, `lnaAgc`, `mixerAgc`, and `overloadDetected`. Examples from the Swing UI that must be represented in the web API: RTL/HydraSDR Bias-T toggles; RSP2 antenna A/B/Hi-Z selection; RSP manual/automatic AGC with LNA/IF gain and overload indication; Airspy/HydraSDR LNA + mixer AGC toggles. `PUT /tuners/{id}` accepts only the fields supported by that tuner type; unsupported fields are rejected with `422`.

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

> **Identifier types**: the `identifiers` field of `AliasDTO` is a list of discriminated-union objects `{ "type": "...", ...fields }`. Supported types: `TALKGROUP`, `TALKGROUP_RANGE`, `RADIO_ID`, `RADIO_ID_RANGE` (all carry `protocol` + `value`/`minValue`/`maxValue`); `P25_FULLY_QUALIFIED_TALKGROUP`, `P25_FULLY_QUALIFIED_RADIO_ID` (carry `wacn`, `system`, `id`); `DCS` (`code`); `ESN` (`esn`); `LOJACK` (`function`, `id`); `TONES` (`tones` string); `UNIT_STATUS`, `USER_STATUS` (`status` int). The `type` discriminator matches the existing Java identifier enum name.

> **Action types**: the `actions` field is a list of discriminated-union objects. Supported types: `BEEP` (no extra fields — plays a tone on the server's local audio device on alias match); `CLIP` (`filePath` — plays a local audio file on the server); `SCRIPT` (`scriptPath` — executes a script on the server). Actions execute in the server JVM; the web API provides full CRUD over them but browser-side execution is not applicable.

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
| GET | `/broadcasts/{id}/alias-lists` | Alias list names whose audio feeds this broadcast |
| PUT | `/broadcasts/{id}/alias-lists` | Set alias list assignments (body: `string[]`) |

> **Per-type configuration**: `BroadcastConfigDTO.type` discriminates the server kind. Common fields apply to all types (`id`, `name`, `type`, `host`, `port`, `enabled`, `streaming`). Extra fields by type — `BROADCASTIFY_CALLS`: `apiKey`, `systemId`; `BROADCASTIFY_STREAM`: `streamId`, `mountPoint`, `password` (from linked RadioReference account); `ICECAST_HTTP`/`ICECAST_TCP`: `mountPoint`, `password`, `genre`, `description`; `RDIO_SCANNER`: `apiKey`, `systemId`; `OPENMHZ`: `apiKey`, `systemName`, `host`, `maxAgeSeconds`; `SHOUTCAST_V1`/`SHOUTCAST_V2`: `password`, `streamId`. `GET /broadcasts/types` returns each type string with its required fields so the frontend can render the correct form dynamically.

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
| POST | `/audio/test-tone` | Play a desktop-style output/start/drop tone through the currently selected audio device |

**Virtual audio cable support**: On Linux (PulseAudio/PipeWire), Windows (VB-Cable), or macOS (BlackHole), virtual devices appear as standard Java Sound outputs. Selecting one via `PUT /audio/devices/active` lets any other program subscribed to that virtual sink receive sdrtrunk's decoded audio — no change to the web streaming path required.

### System — `SystemController`
| Method | Path | Description |
|---|---|---|
| GET | `/system/status` | Combined status snapshot |
| GET | `/system/resources` | CPU, heap, disk, thread count |
| GET | `/system/info` | Version, uptime, OS, JVM |
| GET | `/system/paths` | Server-side directory paths for logs, recordings, event logs, screen captures, playlists |
| POST | `/system/playlist/reload` | Force reload from disk |
| POST | `/system/playlist/save` | Force save to disk |

### Preferences — `PreferenceController`
| Method | Path | Description |
|---|---|---|
| GET | `/preferences/{category}` | Get preference category |
| PUT | `/preferences/{category}` | Update preference category |

> **Preference categories**: categories are explicit and route-stable: `application`, `audio`, `display`, `talkgroups`, `calls`, `jmbe`, `directories`, `recording`, `mp3`, `tuners`, `calibration`, and `web`. Examples: `application` carries channel auto-start timeout and automatic diagnostic monitoring; `display` carries decode-event timestamp format; `calls` carries duplicate-call detection enablement and duplicate-call timeout; `jmbe` carries the missing-library alert preference; `tuners` carries channelizer type and SDRPlay RSPduo selection mode.

### Diagnostics — `DiagnosticsController`
Diagnostics page state is aggregated from `SystemController` (`/system/status`, `/system/resources`, `/system/info`) plus the log/report endpoints below.

| Method | Path | Description |
|---|---|---|
| GET | `/diagnostics/logs` | Recent log entries (`?lines=`, `?filter=`) |
| GET | `/diagnostics/reports/processing` | Download processing diagnostic report as `.txt` — triggers `DiagnosticMonitor.generateProcessingDiagnosticReport()` |
| POST | `/diagnostics/reports/processing` | Legacy compatibility alias for existing POST-based download clients |
| GET | `/diagnostics/reports/thread-dump` | Download thread dump report as `.txt` — triggers `DiagnosticMonitor.generateThreadDumpReport()` |
| POST | `/diagnostics/reports/thread-dump` | Legacy compatibility alias for existing POST-based download clients |

### Integrations — `IntegrationController`
| Method | Path | Description |
|---|---|---|
| POST | `/integrations/radioreference/login` | Authenticate with RadioReference |
| GET | `/integrations/radioreference/systems` | Browse systems |
| POST | `/integrations/radioreference/import` | Import channels/aliases |

### Playlists — `PlaylistController`
| Method | Path | Description |
|---|---|---|
| GET | `/playlists` | List all playlist XML files on disk |
| GET | `/playlists/active` | Name and path of the currently active playlist |
| POST | `/playlists/active` | Switch active playlist by name (triggers `PlaylistManager` reload) |
| POST | `/playlists` | Create a new empty playlist file (body: `{ "name": "..." }`) |
| POST | `/playlists/clone` | Clone the active playlist to a new name (body: `{ "name": "..." }`) |
| DELETE | `/playlists` | Delete a named playlist file (`?name=`) — rejected if it is the currently active playlist |

### Icons — `IconController`
| Method | Path | Description |
|---|---|---|
| GET | `/icons` | List all icons (id, name, `default` flag) |
| POST | `/icons` | Upload a new PNG icon (`multipart/form-data`; fields: `file` + `name`) |
| DELETE | `/icons/{id}` | Delete an icon — rejected if it is the default icon or referenced by any alias |
| PUT | `/icons/{id}/default` | Set this icon as the default alias icon |

### JMBE Library — `JmbeController`
| Method | Path | Description |
|---|---|---|
| GET | `/jmbe` | Status: `installed`, `version`, `latestVersion`, `libraryPath` |
| PUT | `/jmbe/path` | Set or reset the JMBE library path (body: `{ "path": "..." }`; blank path clears the configured library) |
| POST | `/jmbe/download` | Trigger async download and build of the latest JMBE release; returns `202 Accepted`; progress published on `/topic/jmbe/status` |

### Calibration — `CalibrationController`
| Method | Path | Description |
|---|---|---|
| GET | `/calibration/status` | Current vector calibration status: enabled flag, hide-dialog flag, pending/total counts, last run state |
| POST | `/calibration/run` | Trigger async vector calibration run; returns `202 Accepted`; progress published on `/topic/calibration/status` |
| POST | `/calibration/reset` | Reset stored calibration results so a fresh run can be started |

### Message Recording Decoder — `RecordingDecoderController`
| Method | Path | Description |
|---|---|---|
| POST | `/recordings/decode` | Upload a `.bits` file with `?protocol=` (`DMR`, `P25_P1`, `P25_P2`); returns paged JSON array of decoded message frames — stateless, decode-on-demand, no files stored |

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
| `/topic/channels/signal` | `SignalQualityDTO` | Per-channel signal metrics (power dBm, squelch threshold, SNR) — throttled to ≤ 4 Hz per channel |
| `/topic/map/entities` | `MapEntityDTO[]` | Plottable entity batch published when GPS/location identifiers are decoded |
| `/topic/jmbe/status` | `JmbeStatusDTO` | JMBE download/build progress and completion |
| `/topic/calibration/status` | `CalibrationStatusDTO` | Vector calibration progress and completion |

### Binary WebSocket — raw frames

| Path | Format | Description |
|---|---|---|
| `/ws/audio/{channelId}` | MP3 frames | Live audio for channel |
| `/ws/audio/all` | MP3 frames | Priority-mixed audio |
| `/ws/spectrum/{tunerId}` | Binary frame (see below) | FFT + waterfall data |

**Spectrum binary frame format:**
```
[centerFreq: int64 BE][sampleRate: float32 BE][binCount: uint16 BE]
[dB values: float32 BE × binCount]
```
`centerFreq` is `int64` (8 bytes, big-endian) — `uint32` overflows at 4.29 GHz and several supported SDRs (HackRF One, Airspy HF+) already operate above that ceiling. `sampleRate` is `float32` (4 bytes, big-endian), representing the per-tuner sample rate in Hz. `binCount` is `uint16` (2 bytes, big-endian). dB values are `float32` (4 bytes each, big-endian), one per bin — not `int16`. No timestamp field is present in the frame. Frame rate is controlled server-side (default 20 fps). Unregisters the FFT pipeline when no clients are connected (reference counting per tuner).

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
| `TunerDTO` | `id`, `type`, `name`, `centerFrequency`, `sampleRate`, `enabled`, `errorPpm`, `gain`, optional `biasTEnabled`, `antennaPort`, `agcMode`, `lnaGain`, `ifGain`, `mixerGain`, `lnaAgc`, `mixerAgc`, `overloadDetected` |
| `AliasDTO` | `id`, `name`, `listName`, `color`, `priority`, `recordable`, `streamable`, `identifiers`, `actions` |
| `AliasListDTO` | `name`, `aliases` |
| `DecodeEventDTO` | `channelId`, `timestamp`, `type`, `protocol`, `fromId`, `toId`, `description`, `duration` |
| `CallDTO` | `callId`, `channelId`, `startTime`, `endTime`, `fromId`, `toId`, `encrypted`, `state` |
| `BroadcastConfigDTO` | `id`, `name`, `type`, `host`, `port`, `mountpoint`, `enabled`, `streaming` |
| `RecordingDTO` | `id`, `channelId`, `startTime`, `duration`, `filePath`, `sizeBytes` |
| `SystemStatusDTO` | `uptime`, `cpuPercent`, `heapUsedMb`, `heapTotalMb`, `threadCount`, `activeChannels`, `activeTuners` |
| `ChannelMapDTO` | `id`, `name`, `entries` (frequency → name) |
| `PlaylistFileDTO` | `name`, `path`, `active` |
| `IconDTO` | `id`, `name`, `defaultIcon` (bool) |
| `SignalQualityDTO` | `channelId`, `powerDb` (float), `squelchDb` (float), `snrDb` (float), `symbolRate` |
| `MapEntityDTO` | `id`, `label`, `latitude`, `longitude`, `lastSeen` (epoch ms), `protocol`, `aliasColor`, `aliasIcon` |
| `JmbeStatusDTO` | `installed` (bool), `version`, `latestVersion`, `libraryPath`, `building` (bool), `buildProgress` (0–100) |
| `BroadcastAliasAssignmentDTO` | `broadcastId`, `aliasListNames: string[]` |
| `SystemPathsDTO` | `applicationLogs`, `recordings`, `eventLogs`, `screenCaptures`, `playlists` |
| `CalibrationStatusDTO` | `vectorEnabled`, `hideDialog`, `running`, `pendingCount`, `totalCount`, `currentCalibration`, `percentComplete` |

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
- **`html-to-image`** or equivalent DOM/canvas export helper — client-side PNG export for adapted screen-capture workflows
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
        ReportDownload.tsx    # Download Processing Report + Thread Dump buttons
      settings/
        PreferencesPage.tsx   # Umbrella page; nested sub-routes below
        ApplicationSettings.tsx # Auto-start timeout, diagnostic monitoring
        WebServerSettings.tsx
        AudioSettings.tsx     # Output device selector, volume, tone frequencies
        CalibrationSettings.tsx # Vector calibration status, run, reset, hide-dialog toggle
        EventDisplaySettings.tsx # Decode event timestamp format
        TalkgroupSettings.tsx # Talkgroup/radio ID display format
        CallSettings.tsx      # Duplicate call detection, call timeout
        JmbeSettings.tsx      # JMBE path + install status + download trigger
        DirectorySettings.tsx # Recordings, logs, captures, playlists paths
        RecordingSettings.tsx
        DecoderSettings.tsx
        MP3Settings.tsx       # MP3 bitrate and quality
        TunerSettings.tsx     # Channelizer type, RSPduo selection mode
      playlists/
        PlaylistManager.tsx   # List, switch active, create, clone, delete
      icons/
        IconManager.tsx       # Table + upload + delete + Set Default
      map/
        MapView.tsx           # Leaflet map, entity markers from /topic/map/entities
        EntityMarker.tsx      # Alias-coloured/iconised marker component
      recordings/viewer/
        MessageRecordingViewer.tsx  # Upload .bits, select protocol, show decoded frames
      common/
        CaptureViewButton.tsx # Client-side PNG export of the current web view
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
| `/settings` | `PreferencesPage` | All preference categories (sidebar navigation) |
| `/settings/application` | `ApplicationSettings` | Channel auto-start timeout, automatic diagnostic monitoring |
| `/settings/web` | `WebServerSettings` | Web server port, auth, CORS |
| `/settings/audio` | `AudioSettings` | Output device, volumes, tone frequencies |
| `/settings/calibration` | `CalibrationSettings` | Vector calibration status, run/reset, hide-dialog toggle |
| `/settings/display` | `EventDisplaySettings` | Decode event timestamp format |
| `/settings/talkgroups` | `TalkgroupSettings` | Talkgroup/radio ID display format |
| `/settings/calls` | `CallSettings` | Duplicate detection, call timeout |
| `/settings/jmbe` | `JmbeSettings` | JMBE library path, version, download |
| `/settings/directories` | `DirectorySettings` | Recordings, logs, captures, playlists paths |
| `/settings/recording` | `RecordingSettings` | Recording format options |
| `/settings/mp3` | `MP3Settings` | MP3 bitrate and quality |
| `/settings/tuners` | `TunerSettings` | Channelizer type and SDRPlay RSPduo selection mode |
| `/playlists` | `PlaylistManager` | Playlist file management |
| `/icons` | `IconManager` | Custom alias icon management |
| `/map` | `MapView` | Live entity map (Leaflet, STOMP `/topic/map/entities`) |
| `/recordings/viewer` | `MessageRecordingViewer` | Upload `.bits` file, decode and inspect messages |
| `/login` | `LoginPage` | Auth (shown when unauthenticated) |

### Component Notes

**`SpectrumCanvas` / `WaterfallCanvas`**: Write directly to canvas via `useRef` inside `requestAnimationFrame` — never go through React state. Waterfall uses scrolling `ImageData` with `putImageData` for efficient row-by-row updates.

**`NowPlaying`**: Batches 100ms of WebSocket events before a single Zustand `set()` call — avoids per-event React re-renders.

**`AudioPlayer`**: Rendered once in `AppShell` outside the route outlet. Primary transport: `<audio src="/api/v1/audio/stream/{channelId}">`. Activates only after first user gesture to satisfy browser autoplay policy. Keepalive silence frames from `WebAudioService` keep the chunked connection alive through quiet periods; `AudioEngine.ts` additionally implements reconnect-on-close with exponential backoff for cases where a proxy enforces a hard timeout regardless.

### Desktop Utilities and Web Adaptations

- **Open-folder actions** (`Application Log Files`, `Audio Recordings`, `Channel Event Log Files`, `Screen Captures` in the Swing View menu): browsers cannot reliably open the server's file manager, so the web app exposes these paths via `GET /system/paths` and shows them in `DirectorySettings`; where a concrete file list exists (recordings, diagnostic reports), the web app offers direct download/listing instead of launching a folder.
- **Screen Capture** (Swing `Alt+C` main-window PNG capture): adapted to a client-side `CaptureViewButton` that exports the current web route or canvas-heavy view (Dashboard, Spectrum, Map, Monitoring) to PNG. This keeps the workflow web-accessible without pretending a server-side desktop window exists.
- **Channel Auto-Start dialog** (`ChannelAutoStartFrame` countdown): the web/headless equivalent is an application setting (`channelAutoStartTimeoutSeconds`) plus a non-modal startup banner if the web client is already connected during the countdown. There is no blocking modal in web mode; if no browser is connected, channels auto-start when the timeout expires.
- **Vector Calibration**: adapted to a dedicated `CalibrationSettings` page backed by `CalibrationController` and `/topic/calibration/status`, with run/reset/progress and hide-dialog preference management. The long-running calibration process is asynchronous instead of modal.

### Final Parity Classification

Under the stricter rule for this project, every meaningful operator workflow must be reachable from the web platform. The only acceptable Swing-only items are internal engineering tools.

- **Must-have parity**: channel CRUD and full decoder configuration; alias CRUD with all identifier and action types; tuner CRUD with all hardware-specific controls; broadcast CRUD for all supported server types; playlists; channel maps; live monitoring; event/message history; audio playback and device selection; spectrum/waterfall; recordings; diagnostics and reports; icon management; RadioReference flows; all operator-facing preferences; map plotting and track management; JMBE management; message-recording decode viewer.
- **Adapted-for-web**: open-folder menu actions become path display and downloadable resources; the channel auto-start countdown dialog becomes a startup banner plus settings; screen capture becomes client-side view export; per-tuner pop-out windows become route-based pages like `/spectrum/:tunerId`; modal dialogs and `JOptionPane` error flows become `ProblemDetail` responses plus React dialogs/toasts; file chooser flows become upload controls or explicit path inputs; vector calibration becomes an asynchronous settings workflow with progress streaming.
- **Acceptable Swing-only**: internal/developer DSP viewers and test harnesses only, such as `ChannelizerViewer`, `ChannelizerViewer2`, `HeterodyneChannelizerViewer`, `SynthesizerViewer`, `NoiseSquelchTestApplication`, low-level sync/constellation debug viewers, and other engineering-only diagnostic tools that are not part of normal operator workflows.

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
Spring Boot starts on daemon thread. Basic read-only REST (`/system/status`, `/channels`, `/tuners`). React shell with routing, dashboard skeleton. Auth in this phase is HTTP Basic with a bcrypt-hashed password auto-generated on first launch; the full JWT design specified in §4 is the target and is implemented in Phase 7. See §12 for file targets.

**Verify**: `curl -u admin:<generated-password> :8080/api/v1/system/status` returns JSON; `GET /api/v1/channels` returns channel list

### Phase 2 — UUID Backfill + Full CRUD
Backfill IDs on `Channel`, `Alias`, `ChannelMap`, `BroadcastConfiguration`. Complete all service facades. Full CRUD REST for channels (full decoder config schema per §4), aliases (all identifier and action unions), broadcasts (all server types including OpenMHz), channel maps, playlists, icons, and all preference categories. Full tuner hardware controls in `TunerDTO`. See §12 for file targets.

**Verify**: Create/edit/delete channel via REST with full decoder config; open sdrtrunk Swing UI and see change reflected immediately  
**Verify**: Upload an icon, assign it to an alias, verify it appears in `GET /aliases/{id}`  
**Verify**: Switch active playlist via REST; sdrtrunk reloads the correct playlist

### Phase 3 — Real-Time Events
STOMP WebSocket bridge services. Dashboard live updates. NowPlaying monitoring page.

**Verify**: Open browser, subscribe STOMP, start a channel in Swing UI, see event arrive in browser within 200ms

### Phase 4 — Audio Streaming
`WebAudioService` with `AudioSegment` consumer count management. Chunked HTTP MP3 endpoints. `AudioPlayer` component in frontend. `GET /audio/devices` + `PUT /audio/devices/active` for remote output device switching (enables virtual cable routing to other programs).

**Verify**: Click an active call in NowPlaying, hear audio in browser tab  
**Verify**: Switch output device to a virtual cable via API; confirm another program on the same machine receives the audio

### Phase 5 — Spectral Display
`WebSpectralService` binary WebSocket. `SpectrumCanvas` + `WaterfallCanvas` with `requestAnimationFrame`. Per-tuner lifecycle with reference counting. The DFT pipeline integration, binary WS frame format, and `int64` center-frequency field carry the highest integration risk of any phase — placed before recordings and diagnostics so that risk is resolved while momentum is high.

**Verify**: Open `/spectrum`, see live FFT updating at 20fps; close tab, confirm `ComplexDftProcessor` is unregistered

### Phase 6 — Recordings + Diagnostics + JMBE Download
`RecordingController` + `RecordingList`/`RecordingPlayer`. `DiagnosticsPage` + `LogViewer` + `ReportDownload` (browser-downloadable `.txt` processing and thread-dump reports). JMBE async download/build with `/topic/jmbe/status` progress in `JmbeSettings`. `MessageRecordingViewer` + `POST /recordings/decode` for `.bits` inspection. Lower integration risk than spectral display; fits cleanly once the binary WS path is proven. See §12 for file targets.

**Verify**: Completed recording appears in browser; download plays correctly  
**Verify**: "Download Processing Report" button triggers file download in the browser  
**Verify**: JMBE download/build progress bar updates in real time  
**Verify**: Upload a P25 Phase 1 `.bits` file in `MessageRecordingViewer`; decoded frames displayed in table

### Phase 7 — Integrations + Polish + Map + Calibration
RadioReference integration. Leaflet map with follow/unfollow, track history, center-on-selection, and persisted default center/zoom. Signal-quality panel in `ChannelDetail`. `CalibrationSettings` with async run/reset/progress. `CaptureViewButton` PNG export. JWT auth upgrade. HTTPS, reverse-proxy base-path support, browser notifications, keyboard shortcuts, responsive design, theme toggle, and E2E coverage. See §12 for file targets.

**Verify**: Every operator-facing Swing workflow has a web-accessible equivalent  
**Verify**: JWT login required with auth enabled; application works behind a reverse proxy with a non-root base path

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
| `…/web/ServiceBeanInitializer.java` | `ApplicationContextInitializer` — registers all service singletons before context refresh |
| `…/web/WebConfiguration.java` | Bean wiring, CORS, SPA fallback |
| `…/web/WebSocketConfiguration.java` | STOMP + binary WS |
| `…/web/FxThreadHelper.java` | `runOnFxThread()` utility |
| `…/web/controller/*.java` | ~18 REST controllers (see §4 for full list) |
| `…/web/dto/*.java` | ~20 DTO classes (see §6 for full list) |
| `…/web/service/*.java` | ~15 service facades (see §3 for full list) |
| `…/web/bridge/WebEventBridgeService.java` | Decode event → STOMP |
| `…/web/bridge/WebAudioService.java` | AudioSegment → binary WS |
| `…/web/bridge/WebSpectralService.java` | FFT → binary WS |
| `…/web/bridge/WebMapBridgeService.java` | Location identifiers → `/topic/map/entities` |
| `…/web/bridge/WebSignalBridgeService.java` | Signal quality metrics → `/topic/channels/signal` (throttled ≤ 4 Hz) |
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
| 2 | CRUD operations update playlist XML; UUIDs written immediately after backfill (one-time migration write, not deferred) |
| 2 | Start/stop channel via REST; Swing UI reflects state change |
| 3 | STOMP decode events arrive in browser within 200ms of radio activity |
| 4 | Click active call → hear audio; `mConsumerCount` returns to 0 after close |
| 5 | FFT frames arrive at 20fps; closing browser tab unregisters processor |
| 6 | Completed recording downloadable; diagnostics page shows current state |
| 7 | JWT login required with auth enabled; works behind reverse proxy with base path |

**Unit tests**: DTO mappers, UUID backfill, service facade mutations against fixture XML  
**Frontend E2E target**: Login → dashboard updates → channel start/stop → live call playback → recording download
Current baseline: Playwright covers login redirect, dashboard load, diagnostics rendering, and diagnostics report download against the live embedded app.

---

## 12. Phase-by-Phase Checkbox Backlog

### Phase 1 — Foundation
- [x] Embed Spring Boot as a library with `WebServerManager` and `ServiceBeanInitializer`
- [x] Start/stop web lifecycle from `SDRTrunk.java`
- [x] Initialize JavaFX in headless mode and preserve graceful-degradation startup behavior
- [x] Wire `WebServerPreference` into `UserPreferences`
- [x] Add optional HTTP Basic auth with generated initial password and bcrypt storage
- [x] Stand up SPA static serving, CORS, and Vite dev proxy compatibility
- [x] Expose read-only REST endpoints for system status, channels, and tuners
- [x] Scaffold the React app shell, routing, auth guard, and dashboard skeleton
- [x] Verify `GET /api/v1/system/status` and `GET /api/v1/channels` — standalone MockMvc tests pass (7/7)

### Phase 2 — UUID Backfill + Full CRUD
- [x] Backfill and persist UUIDs for `Channel`, `Alias`, `ChannelMap`, and `BroadcastConfiguration`
- [x] Implement full channel CRUD with explicit decoder-specific schema fields
- [x] Implement `auxiliaryDecoders`, `recordingTypes`, and `eventLogTypes` as explicit API shapes
- [x] Implement full tuner CRUD including sample rate, PPM, Bias-T, antenna selection (RSP2), AGC/LNA/mixer settings, and recording-tuner add/remove (overload state deferred to Phase 3 STOMP)
- [x] Implement full alias CRUD with all identifier unions and action unions
- [x] Implement full channel map CRUD
- [x] Implement full broadcast CRUD for Broadcastify, Icecast HTTP/TCP, Shoutcast v1/v2, RdioScanner, and OpenMHz
- [x] Implement broadcast alias-list assignment endpoints and UI
- [x] Implement playlist list/switch/create/clone/delete endpoints and `PlaylistManager` page
- [x] Implement icon list/upload/delete/set-default endpoints and `IconManager` page
- [x] Implement preferences endpoints for application, audio, display, talkgroups, calls, JMBE, directories, recording, MP3, tuners, and web settings
- [x] Implement preferences frontend pages for application, audio, display, talkgroups, calls, JMBE, directories, recording, MP3, tuners, and web settings
- [x] Implement JMBE status/path endpoints
- [x] Implement `JmbeSettings` frontend page
- [x] Implement `GET /system/paths` endpoint
- [x] Surface streaming path in `DirectorySettings` frontend page (add `streaming` to `/api/v1/system/paths` response)
- [x] Verify CRUD changes reflect immediately in the Swing application and persist correctly

### Phase 3 — Real-Time Events
- [x] Implement `WebEventBridgeService` and STOMP broker wiring
- [x] Publish `/topic/channels/state`, `/topic/events`, `/topic/events/{channelId}`, `/topic/calls`, `/topic/tuners/state`, `/topic/system/status`, and `/topic/streams`
- [x] Build live dashboard widgets for system status, active channels, and recent events
- [x] Build the `NowPlaying` monitoring workflow with event filtering and click-to-listen handoff
- [x] Build `EventController` (`GET /api/v1/events` with filters) and the `/monitoring/events` `EventTable` route with live `/topic/events` merges
- [x] Surface channel event history and message history in channel detail views
- [x] Verify live events arrive within 200 ms of radio activity

### Phase 4 — Audio Streaming

**Implementation order:**

- [x] **1. `WebAudioService.java`** (`…/web/bridge/`) — Implements `Listener<AudioSegment>`: increment/decrement `mConsumerCount` on session subscribe/unsubscribe; `afterConnectionClosed()` guarantees decrement on browser crash or network drop; 5-second silent MP3 keepalive into each active stream; `@Scheduled` 30-second audit reconciling registered consumers against live WebSocket sessions and logging any orphans as warnings
- [x] **2. `AudioService.java`** (`…/web/service/`) — Enumerate Java Sound output devices via `AudioSystem.getMixerInfo()`; query the active device; set the active device dispatched through `FxThreadHelper`; dispatch desktop-style test tones through the active output device
- [x] **3. `AudioDeviceDTO.java`** (`…/web/dto/`) — `{ name, description, active }` — device-list item returned by `/audio/devices`
- [x] **4. `AudioController.java`** (`…/web/controller/`) — `GET /audio/stream/{channelId}` and `GET /audio/stream/all` as `StreamingResponseBody` chunked HTTP MP3; `GET /audio/devices`; `GET /audio/devices/active`; `PUT /audio/devices/active`; `POST /audio/test-tone`
- [x] **5. Register `WebAudioService` in `WebConfiguration.java`** — declare as `@Bean`; wire it onto the sdrtrunk audio broadcaster in `WebServerManager.start()` (and unwire in `stop()`)
- [x] **6. `audioStore.ts`** (`web/src/store/`) — Zustand store: active channel ID, volume (0–1), muted flag, device list cache
- [x] **7. `useAudioStream.ts`** (`web/src/hooks/`) — Manages `<audio>` src URL lifecycle; gates playback on first user gesture to satisfy autoplay policy; reconnects with exponential backoff on connection close
- [x] **8. `AudioEngine.ts`** (`web/src/components/audio/`) — Volume/mute control and transport URL lifecycle folded directly into `AudioPlayer.tsx` and `useAudioStream.ts`; no separate `AudioEngine.ts` file; `<audio>` element approach used instead of Web Audio API gain node
- [x] **9. `AudioPlayer.tsx`** (`web/src/components/audio/`) — Persistent bottom bar rendered once inside `AppShell` (outside route outlet); channel selector, play/pause toggle, volume slider; connects `audioStore` ↔ `useAudioStream`
- [x] **10. `AudioSettings.tsx`** — Output device selector implemented as enhanced `AudioSection` in the existing `Settings.tsx` page; populated from `GET /audio/devices`; issues `PUT /audio/devices/active` on selection change
- [ ] Verify: click active call in `NowPlaying`, hear audio in the browser tab; `mConsumerCount` returns to 0 after tab close; periodic audit logs no orphaned consumers
- [ ] Verify: switch output device to a virtual cable via the web UI; confirm another program on the same machine receives the decoded audio

### Phase 5 — Spectral Display
- [x] Implement `WebSpectralService` binary WebSocket bridge
- [x] Build `/spectrum` and `/spectrum/:tunerId` with FFT, waterfall, and tuner selection
- [x] Expose frame-rate, DFT-size, smoothing, and window controls in `SpectrumControls`
- [x] Support per-tuner route navigation in place of Swing pop-out spectrum windows
- [x] Verify processor lifecycle cleanup when clients disconnect

### Phase 6 — Recordings + Diagnostics + JMBE Download
- [x] Implement recording list, metadata, download, and delete flows
- [x] Build `RecordingList` and `RecordingPlayer`
- [x] Publish newly completed recordings to `/topic/recordings` and merge them into `RecordingList` live while retaining periodic reconciliation polling
- [x] Implement `POST /recordings/decode` and `MessageRecordingViewer` for `.bits` inspection
- [x] Implement diagnostics status, filtered log viewing, and report downloads
- [x] Build `DiagnosticsPage`, `LogViewer`, and `ReportDownload`
- [x] Implement async JMBE download/build with `/topic/jmbe/status` progress
- [ ] Verify recording playback, report downloads, and JMBE progress all work from the web UI

Current runtime evidence: Playwright validates login redirect, dashboard load, diagnostics rendering, and processing-report download against a live headless server. Recording playback and JMBE progress still need browser automation.

### Phase 7 — Integrations + Polish + Map + Calibration
- [x] Implement Leaflet-based `MapView` with marker popovers, side list, follow/unfollow, center-on-selection, track-history length, delete selected/all tracks, and persisted default center/zoom
- [x] Implement `WebMapBridgeService` and `/topic/map/entities`
- [x] Implement `WebSignalBridgeService`, `/topic/channels/signal`, and the signal-quality panel in `ChannelDetail`
- [x] Implement RadioReference login, browsing, and import workflows in the web UI
- [x] Implement `CalibrationController`, `/topic/calibration/status`, and `CalibrationSettings` with run/reset/progress/hide-dialog controls
- [x] Implement `CaptureViewButton` and client-side PNG export for key pages
- [x] Replace HTTP Basic auth with JWT access-token plus `httpOnly` refresh-cookie auth
- [x] Add baseline Playwright E2E coverage for login redirect, dashboard load, diagnostics rendering, and report download
- [x] Add browser notifications (opt-in via Settings → Notifications), keyboard shortcuts (`k` audio toggle, `m` mute), collapsible sidebar (responsive layout), and expanded E2E coverage (`e2e/ui-features.spec.ts`)
- [x] Close remaining playlist file-management parity gaps: add-existing registration plus remove-from-known workflow without deleting files
- [x] Close remaining channel-editor parity gaps: channel clone plus multi-frequency, preferred-tuner/frequency, rotation-delay, and auto-start-order editing
- [x] Polish broadcast configuration workflows with refresh, duplicate-as-new, and split configuration versus alias-routing editing
- [ ] Add reverse-proxy base-path support and theme toggle
- [ ] Verify every operator-facing Swing workflow has a web-accessible equivalent

### Internal / Developer-Only Tools
- [ ] Keep internal DSP debug viewers and test harnesses explicitly out of operator web scope unless a concrete operational need appears
