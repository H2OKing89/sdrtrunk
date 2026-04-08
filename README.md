![Gradle Build](https://github.com/dsheirer/sdrtrunk/actions/workflows/gradle.yml/badge.svg)
![Nightly Release](https://github.com/dsheirer/sdrtrunk/actions/workflows/nightly.yml/badge.svg)

# MacOS Tahoe 26.1 Users - Attention:
Changes to USB support in Tahoe version 26.x cause sdrtrunk to fail to launch.  Do the following to install the latest libusb and create a symbolic link and then use the nightly build which includes an updated usb4java native library for Tahoe with ARM processor.  There may still be issue(s) with MacOS accessing your USB SDR tuners.

```
brew install libusb --HEAD
cd /opt
sudo mkdir local
cd local
sudo mkdir lib
```
Next, find where brew installed the libusb library, for example: ```/opt/homebrew/Cellar/libusb/HEAD-9ceaa52/lib/libusb-1.0.0.dylib```    Note: the folder "HEAD-9ceaa52" is the version stamp for HEAD when you installed from it.

Finally, create a symbolic link from the installed library to the place where usb4java is expecting to find libusb (/opt/local/lib/libusb-1.0.0.dylib)

```
sudo ln -s /opt/homebrew/Cellar/libusb/HEAD-9ceaa52/lib/libusb-1.0.0.dylib /opt/local/lib/libusb-1.0.0.dylib
```

# sdrtrunk
A cross-platform java application for decoding, monitoring, recording and streaming trunked mobile and related radio protocols using Software Defined Radios (SDR).

* [Help/Wiki Home Page](https://github.com/DSheirer/sdrtrunk/wiki)
* [Getting Started](https://github.com/DSheirer/sdrtrunk/wiki/Getting-Started)
* [User's Manual](https://github.com/DSheirer/sdrtrunk/wiki/User-Manual)
* [Download](https://github.com/DSheirer/sdrtrunk/releases)
* [Support](https://github.com/DSheirer/sdrtrunk/wiki/Support)

![sdrtrunk Application](https://github.com/DSheirer/sdrtrunk/wiki/images/sdrtrunk.png)
**Figure 1:** sdrtrunk Application Screenshot

## Download the Latest Release
All release versions of sdrtrunk are available from the [releases](https://github.com/DSheirer/sdrtrunk/releases) tab.

* **(alpha)** These versions are under development feature previews and likely to contain bugs and unexpected behavior.
* **(beta)** These versions are currently being tested for bugs and functionality prior to final release.
* **(final)** These versions have been tested and are the current release version.

## Download Nightly Software Build
The [nightly](https://github.com/DSheirer/sdrtrunk/releases/tag/nightly) release contains current builds of the software 
for all supported operating systems.  This version of the software may contain bugs and may not run correctly.  However, 
it let's you preview the most recent changes and fixes before the next software release.  **Always backup your 
playlist(s) before you use the nightly builds.**  Note: the nightly release is updated each time code changes are 
committed to the code base, so it's not really 'nightly' as much as it is 'current'.

## Minimum System Requirements
* **Operating System:** Windows (~~32 or~~ 64-bit), Linux (~~32 or~~ 64-bit) or Mac (64-bit, 12.x or higher)
* **CPU:** 4-core
* **RAM:** 8GB or more (preferred).  Depending on usage, 4GB may be sufficient.

## Web Console Bind Address
The embedded web console binds to localhost (`127.0.0.1`) by default.

To allow LAN access, change the `web.server.bind.address` preference to a specific interface address or to `0.0.0.0`.

> **Security warning:** Binding to `0.0.0.0` exposes the web console on every network interface. Ensure you have
> authentication enabled and a firewall in place before doing this on untrusted networks.

### Authentication

HTTP Basic authentication is available and configured via the **Web** preferences page (Settings → Web) in the desktop
GUI, or by setting the following environment variables before launching sdrtrunk:

```
SDRTRUNK_WEB_USERNAME=<your-username>
SDRTRUNK_WEB_PASSWORD=<your-password>
```

When credentials are set, every request to `/api/**` and the WebSocket endpoint requires them. If you have not
set credentials, the API is unauthenticated — **do not bind to a non-loopback address without either enabling
authentication or protecting the port with a firewall or reverse proxy that enforces its own auth layer.**

> JWT-based token auth (replacing HTTP Basic) is planned for a future release. Until then, consider placing
> a reverse proxy such as nginx or Caddy in front of the web console for production deployments.

### CORS Origins (REST + WebSocket)

Set `web.server.cors.allowed.origins` in the desktop Web preferences to a comma-separated list of explicit
`http://` or `https://` origins for every UI host that should access the embedded server.

At startup, this preference is normalized into the runtime property `web.cors.allowed-origins`, then consumed by:

- `WebConfiguration` (`mCorsAllowedOrigins`) for `/api/**`
- `WebSocketConfiguration` (`mCorsAllowedOrigins`) for `/ws/stomp`
- `BinaryWebSocketConfiguration` (`mCorsAllowedOrigins`) for `/ws/spectrum`

Production guidance:

- Use explicit origins only (for example `https://console.example.com,https://ops.example.com`).
- Do not use wildcard origins for authenticated deployments.
- Keep localhost dev origins out of production unless they are intentionally required.

## Web Console Frontend Tooling
The web frontend workspace under `web/` requires Node.js 20.11 or newer.

This requirement aligns with `web/package.json` (`engines.node`) and ensures tooling that depends on modern ESM
features works consistently across local development and CI-like environments.

## Local Configuration Templates

Local machine-specific configuration and secrets should be kept outside version control.

- Copy `config/config.yaml.example` to `config/config.yaml` for local YAML overrides.
- Copy `config/.env.example` to `config/.env` for local environment secrets.

The concrete `config/config.yaml` and `config/.env` files are intentionally gitignored.

## VS Code Debugging
This repository does not set `java.debug.settings.onBuildFailureProceed` in workspace settings. Developers who want VS Code to allow debugging past local Java 25 incubating-module warnings should enable `java.debug.settings.onBuildFailureProceed: true` in their personal User Settings, not in the shared workspace settings.

## Java 25 Compatibility
This project depends on the incubator Project Panama Vector API via `jdk.incubator.vector`, alongside `--enable-preview`.

- JDK upgrades can break builds or tests when the incubator module or preview behavior changes.
- CI and local runners should keep the Java module flags aligned with Gradle and the shared VS Code test config, including `--add-modules=jdk.incubator.vector,java.naming`; `java.naming` is still required by the embedded Tomcat runtime used by the web server.
- Before moving to a newer JDK, run the Gradle test suite and verify the VS Code Java Test Runner configuration still matches the required preview, native-access, and ByteBuddy flags.
