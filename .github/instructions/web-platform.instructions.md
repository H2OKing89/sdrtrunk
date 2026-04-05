---
description: "Use when working on the sdrtrunk web platform: Spring Boot embedded REST API, service facades, STOMP bridge services, DTOs, REST controllers, or the React/TypeScript frontend. Covers package layout, threading rules, DTO conventions, React patterns, and the WEB_PLATFORM_PLAN.md phase tracking."
applyTo: ["web/**", "src/main/java/io/github/dsheirer/web/**", "src/test/java/io/github/dsheirer/web/**"]
---

# sdrtrunk Web Platform Instructions

## Master Plan

`WEB_PLATFORM_PLAN.md` is the single source of truth for scope and phase ordering.
- Check the **Phase checkbox backlog** (§12) before adding any new feature — if an item is unchecked, it belongs to a future phase.
- Update checkboxes in `WEB_PLATFORM_PLAN.md` immediately after completing an item; do not leave them drifting.
- Never create a web endpoint, page, or DTO that is not in the plan without first describing why in the plan.

---

## Java Backend — `io.github.dsheirer.web`

### Package Layout

| Sub-package | Contents |
|---|---|
| `controller/` | Spring `@RestController` classes |
| `service/` | Service facades over existing JavaFX-thread managers |
| `dto/` | Data Transfer Objects (suffix `DTO`) |
| `bridge/` | JavaFX ↔ Spring thread bridge listeners (`WebEventBridgeService`, `WebAudioService`, etc.) |
| `exception/` | Custom exceptions + `@ControllerAdvice` global handler |
| `security/` | Auth filter, password hash logic |

### New Files

- Every new Java file in `io.github.dsheirer.web` must start with the GPL-3 license header (copy from any existing file in the package — the `copyright.template` file is the canonical source).
- One public type per file; filename matches class name.

### Controllers

```java
@RestController
@RequestMapping("/api/v1/<resource>")
@Tag(name = "<Resource>", description = "...")      // OpenAPI
public class <Resource>Controller {
    private final <Resource>Service m<Resource>Service;

    public <Resource>Controller(<Resource>Service service) {
        m<Resource>Service = service;
    }
    // ...
}
```

- Prefix all private fields with `m` (Hungarian convention used throughout sdrtrunk).
- Use constructor injection only — no `@Autowired` on fields.
- Return `ResponseEntity<?>` on endpoints that can produce error shapes.
- Map client errors to `ProblemDetail` (RFC 9457) via the `GlobalExceptionHandler` `@ControllerAdvice` — do not manually build error JSON in controllers.
- Rate-limit all mutation endpoints (`POST`, `PUT`, `DELETE`) via the existing token-bucket in `WebServerPreference.mutationRateLimitRps`.

### Service Facades

- Service facades own all thread dispatch — controllers must never touch an `ObservableList` directly.
- Mutations that touch JavaFX-thread models go through `FxThreadHelper.runOnFxThread(Runnable)`.
- FX dispatch timeout is configured globally via `FxThreadHelper.setTimeoutSeconds()` (not passed per call).
- Read-only calls inside an `ObservableList` snapshot are safe without `FxThreadHelper` if the list is only ever mutated on the FX thread.
- Timeout → `FxThreadTimeoutException` → `GlobalExceptionHandler` → `503 Service Unavailable` (applies to FX-thread dispatch only).
- Services that wrap **Swing-based models** (e.g., `MapEntityService`) must NOT use `FxThreadHelper`. Instead dispatch mutations to the Swing EDT via `EventQueue.invokeAndWait()` (blocking) or `EventQueue.invokeLater()` (fire-and-forget). Read-only snapshots are safe without EDT dispatch only when all mutations are also confined to the Swing EDT.

### DTOs

- Suffix all DTO classes with `DTO` (e.g., `ChannelDTO`, `TunerDTO`).
- Use plain Java classes or records — no Jackson annotations unless field names differ from Java convention.
- REST identity uses `String id` (UUID, assigned at load time by `PlaylistManager` backfill).
- Never expose internal JavaFX `ObservableList` or `Property` types in DTO fields.

### Bridge Services

- Bridge services (`bridge/`) implement an existing `Listener<T>` interface.
- Always correctly increment/decrement `AudioSegment.mConsumerCount` in `WebAudioService`.
- Implement `afterConnectionClosed()` on `WebSocketHandler` subclasses to guarantee cleanup on abnormal disconnect.

### Spring Boot as Library

- Do **not** use `@SpringBootApplication` or Gradle `bootJar`/`bootRun` tasks — Spring Boot is embedded as a library and started programmatically by `WebServerManager`.
- No static `ApplicationContext` holders; pass all service references via `ServiceBeanInitializer` constructor.

### Auth Credentials

- Web credentials come from env vars `SDRTRUNK_WEB_USERNAME` / `SDRTRUNK_WEB_PASSWORD` — never JVM args, never hardcoded.

### Tests

- Web controller tests use `MockMvc` with `standaloneSetup()` — do not load the full Spring context.
- Run with: `./gradlew test --tests "io.github.dsheirer.web.controller.*Test"`

---

## React Frontend — `web/src`

### Technology Stack

React 19 + TypeScript (strict) + Vite + Tailwind CSS 4 + shadcn/ui.
TanStack Query v5 for REST; Zustand for WebSocket event state; `@stomp/stompjs` via `useStompSubscription` hook.

### Directory Layout

| Path | Contents |
|---|---|
| `src/pages/` | Route-level page components (one file per route concept) |
| `src/components/` | Shared/reusable components |
| `src/hooks/` | Custom React hooks (prefixed `use`) |
| `src/store/` | Zustand stores (suffixed `Store`) |
| `src/api/client.ts` | Axios instance + typed API helper objects |
| `src/utils/` | Pure helpers (format, constants, stable-event utils) |

### TanStack Query Conventions

```ts
// Static / rarely-changing data — never re-fetched
useQuery({ queryKey: ['system', 'info'], queryFn: systemApi.getInfo, staleTime: Infinity })

// Live polling data
useQuery({ queryKey: ['system', 'status'], queryFn: systemApi.getStatus, refetchInterval: 5_000 })
```

- Invalidate relevant query keys immediately after successful mutations.
- Keep `queryKey` arrays stable and descriptive — they are the cache identity.

### STOMP / WebSocket

- All STOMP subscriptions go through the `useStompSubscription(topic, handler)` hook — do not create ad-hoc `SockJS`/`StompClient` instances in components.
- Always `try/catch` JSON parsing inside a STOMP handler and `console.warn` on bad messages:

```ts
useStompSubscription('/topic/events', msg => {
  try { /* ... */ } catch { console.warn('Component: malformed message', msg.body) }
})
```

- Batch Zustand `set()` calls: accumulate 100 ms of events before a single state update to avoid per-event re-renders in high-frequency topics.

### Canvas / Spectrum

- Write FFT/waterfall data directly to canvas via `useRef` inside `requestAnimationFrame` — never through React state.
- Use `putImageData` for row-by-row waterfall updates.

### Audio

- The `<audio>` element for playback must only activate after a user gesture (browser autoplay policy).
- **Phase 1 auth** uses backend-managed HTTP Basic auth (see `authStore.ts` for the module-level credential handling).
- **Phase 2+:** If a later phase introduces bearer/JWT tokens, store them **in memory only** (for example, a module-level variable in `authStore.ts`) — never `localStorage` or `sessionStorage`.

### Coding Style

- Named exports for all components and hooks (no default exports for page components).
- `App.tsx` is the only module with a default export — it is the Vite entry point.
- `interface` for object shapes that may be extended; `type` for unions and computed types.
- Use named `function` declarations for components: `export function MyPage() { ... }`.

---

## Shared Conventions

- API base path: `/api/v1` — all REST endpoints are versioned.
- WebSocket paths: `/ws/stomp` (STOMP/SockJS), `/ws/audio/**`, `/ws/spectrum/**` (raw binary).
- OpenAPI spec auto-generated at `/api/v1/openapi.json`; run `npm run generate-api` after backend changes.
- Vite dev proxy: `/api` and `/ws` proxied to `http://localhost:8080` — no CORS issues in development.
