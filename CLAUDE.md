# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

sdrtrunk is a cross-platform Java application for decoding, monitoring, recording, and streaming trunked mobile radio protocols using Software Defined Radios (SDR). It has a legacy Swing/JavaFX GUI and an embedded Spring Boot REST API with a React web console.

## Build & Run Commands

**Prerequisites:** OpenJDK 25+ with JavaFX modules (recommended: Bellsoft Liberica JDK), Gradle 8.10+, Node.js >=20.11 (for frontend)

```bash
# Run the application (GUI only)
./gradlew run

# Run with embedded web server (add flags as needed)
./gradlew run -Psdrtrunk.web.enabled=true
./gradlew run -Psdrtrunk.web.enabled=true -Psdrtrunk.web.auth.enabled=true -Psdrtrunk.web.port=8080

# Build release for current OS
./gradlew runtimeZipCurrent

# Run all tests
./gradlew test

# Run a single test class
./gradlew test --tests "io.github.dsheirer.web.controller.WebControllerTest"

# Run a specific test method
./gradlew test --tests "io.github.dsheirer.web.controller.WebControllerTest.testSpecificMethod"
```

**Frontend (web/):**
```bash
cd web
npm install
npm run dev          # Vite dev server with hot reload
npm run build        # Production build (tsc + vite build + OpenAPI spec minify)
npm run lint         # ESLint
npm run generate-api # Generate TS client from tracked web/specs/openapi.json
OPENAPI_INPUT=http://127.0.0.1:18080/api/v1/openapi.json npm run generate-api  # Refresh tracked spec from a live server, then regenerate
npx vitest           # Run frontend tests
```

## Architecture

### Dual UI Architecture
The app runs a **Swing/JavaFX desktop GUI** alongside an **embedded Spring Boot web server** (opt-in via `sdrtrunk.web.enabled`; with Gradle use `-Psdrtrunk.web.enabled=true`). The web layer uses a **service facade pattern**: Spring services in `web/service/` wrap existing JavaFX-thread managers, dispatching calls via `Platform.runLater()` through bridge classes in `web/bridge/`.

### Key Layers (Java: `src/main/java/io/github/dsheirer/`)
- **`web/controller/`** - Spring REST endpoints at `/api/v1/*` with OpenAPI/Swagger docs
- **`web/service/`** - Service facades (TunerService, ChannelService, PlaylistService, etc.)
- **`web/bridge/`** - JavaFX thread <-> Spring thread integration
- **`web/dto/`** - Data Transfer Objects for the REST API
- **`module/decode/`** - Protocol decoders (P25, DMR, NXDN, LTR, etc.)
- **`dsp/`** - Digital signal processing (FM, PSK, FSK, AM, AFSK demodulation)
- **`audio/`** - Audio playback, recording, streaming, codecs
- **`source/tuner/`** - SDR hardware drivers (RTL-SDR, HackRF, Airspy, SDRPlay)
- **`channel/`** - Channel state machine and lifecycle
- **`identifier/`** - Call data identifiers (TalkGroup, Radio ID, ESN)
- **`alias/`** - Name/action mapping for identifiers
- **`playlist/`** - Playlist management (XML serialization via Jackson)
- **`eventbus/`** - Application-wide async event distribution

### Frontend (web/)
React 19.0 (package: `react@^19.0.0`) + TypeScript + Vite + Tailwind CSS 4. State management via Zustand + TanStack Query. Real-time updates via STOMP/SockJS WebSocket (`@stomp/stompjs`).

### Serialization
Playlists and configuration use **Jackson XML** (`jackson-dataformat-xml`). REST API uses JSON.

## Key Build Details

- Java 25 with `--enable-preview` and `--add-modules=jdk.incubator.vector` (Project Panama Vector API — **incubator/experimental**: this API may change or be removed between Java releases; always test on a new JDK before upgrading and pin the Java version in CI)
- `-parameters` compiler flag required for Spring `@PathVariable`/`@RequestParam` name binding
- Spring Boot is used as a **library** (not bootJar) to preserve `org.beryx.runtime` plugin for jlink packaging

## Web Configuration

- Binds to `127.0.0.1` by default; change `web.server.bind.address` preference to `0.0.0.0` for LAN access
- CORS origins: set `web.server.cors.allowed.origins` preference (comma-separated explicit origins); consumed by `WebConfiguration`, `WebSocketConfiguration`, and `BinaryWebSocketConfiguration`
- Auth credentials via env vars `SDRTRUNK_WEB_USERNAME` / `SDRTRUNK_WEB_PASSWORD` (not JVM args, to avoid process listing exposure)
- Local overrides: copy `config/config.yaml.example` → `config/config.yaml` and `config/.env.example` → `config/.env` (both gitignored)

## Testing

- JUnit 6 (Jupiter 6.0.1) + Mockito 5 + Spring MockMvc
- Tests in `src/test/java/io/github/dsheirer/`
- Web controller tests use `MockMvc` with `standaloneSetup()` pattern
- ByteBuddy experimental mode enabled for Java 25 compatibility

## Entry Point

`io.github.dsheirer.gui.SDRTrunk` - main class that bootstraps both the desktop GUI and (optionally) the embedded web server.
