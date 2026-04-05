# sdrtrunk Desktop GUI Dissection

<!--
version: 1.0.0
lastUpdated: 2026-04-04
maintainer: Dennis Sheirer <dsheirer@users.noreply.github.com>
reviewFrequency: 6 months
CI: docs-check pipeline — validates that all linked .java paths exist under src/main/java
-->

## Scope

- This document is a static source-level dissection of the legacy desktop GUI as implemented under `src/main/java`.
- It covers the Swing and JavaFX desktop application surfaces.
- It does not cover the embedded web server or the React web console under `web/`.
- When code paths and UI intuition disagree, the code is treated as the source of truth.

## 1. Executive Summary

sdrtrunk has a hybrid desktop GUI:

- The main operator shell is a Swing `JFrame` created in [src/main/java/io/github/dsheirer/gui/SDRTrunk.java](src/main/java/io/github/dsheirer/gui/SDRTrunk.java).
- Secondary editors and tools are JavaFX `Stage` or `Dialog` instances managed by [src/main/java/io/github/dsheirer/gui/JavaFxWindowManager.java](src/main/java/io/github/dsheirer/gui/JavaFxWindowManager.java).
- Navigation between Swing and JavaFX is mostly event-driven through `MyEventBus` request objects such as `ViewPlaylistRequest`, `ViewUserPreferenceEditorRequest`, `ViewIconManagerRequest`, `ViewRecordingViewerRequest`, `ViewChannelMapEditorRequest`, and `JmbeEditorRequest`.
- The main shell is not a single monolithic panel. It is a vertical composition of:
  - a spectral display area,
  - a controller area with tabs for Now Playing, Map, and Tuners,
  - an optional streaming status panel,
  - an optional JavaFX resource status strip.

## 2. Core UI Architecture

### 2.1 Swing shell + JavaFX satellites

- Swing owns the primary window, the spectrum panel, the controller tabs, broadcast status, and most immediate operational controls.
- JavaFX owns the large editors and modal workflows:
  - Playlist Editor
  - User Preferences
  - Icon Manager
  - Message Recording Viewer
  - Channel Map Editor
  - JMBE Library Updater
  - Calibration dialog

### 2.2 Window coordination

- [src/main/java/io/github/dsheirer/gui/JavaFxWindowManager.java](src/main/java/io/github/dsheirer/gui/JavaFxWindowManager.java) creates a hidden `JFXPanel` to bootstrap the JavaFX runtime inside the Swing application.
- `Platform.setImplicitExit(false)` keeps JavaFX alive even if all JavaFX windows are hidden.
- `restoreStage(...)` re-shows, focuses, and de-iconifies existing JavaFX stages instead of rebuilding them every time.

### 2.3 Layout technologies in use

- Swing layouts:
  - `MigLayout` for most container layout
  - `JideSplitPane` for primary split panes and tabbed workspace composition
  - `JSplitPane` for some local two-pane layouts
  - `JLayeredPane` for overlay-on-spectrum rendering
- JavaFX layouts:
  - `BorderPane` for large editors
  - `VBox`, `HBox`, `GridPane`, `SplitPane`, `TabPane`, `Accordion`

### 2.4 Persistence and state restoration

- Swing shell persistence:
  - main frame location, size, maximized state
  - spectral panel height
  - controller panel height
- JavaFX stage persistence:
  - stage size and location monitored through `JavaFxPreferences.monitor(...)`
- Visibility preferences saved through `java.util.prefs.Preferences`:
  - streaming status panel visibility
  - resource status panel visibility
  - Now Playing detail tabs visibility
- Global application properties load from `SDRTrunk.properties` in the application root directory.

## 3. Startup Flow

Desktop startup is centralized in [src/main/java/io/github/dsheirer/gui/SDRTrunk.java](src/main/java/io/github/dsheirer/gui/SDRTrunk.java):

1. Create logging, resource monitoring, and load application properties.
2. Configure Swing look and feel on Linux and macOS with Metal + JIDE extension.
3. Start tuner management, settings management, playlist management, diagnostics, and audio subsystems.
4. Create `JavaFxWindowManager` when not running headless.
5. Create the Swing main shell in `initGUI()`.
6. Show the main frame on the EDT.
7. Point the main spectral display at the first available tuner if spectral display is enabled.
8. If vector calibration is pending, show the JavaFX calibration dialog and route the user into the preferences editor if they choose to calibrate.
9. If channels are configured for auto-start, show the auto-start frame.
10. Start the embedded `WebServerManager` in the background. This is outside the desktop GUI surface map.

## 4. Runtime Window Inventory

### 4.1 Primary and secondary runtime surfaces

| Surface | Tech | Initial size | Opened from | Source |
| --- | --- | --- | --- | --- |
| Main application shell | Swing `JFrame` | `1280x800` default | App startup | [src/main/java/io/github/dsheirer/gui/SDRTrunk.java](src/main/java/io/github/dsheirer/gui/SDRTrunk.java) |
| Main spectral display | Swing `JPanel` | Preferred `1280x300` inside main shell | Always embedded | [src/main/java/io/github/dsheirer/spectrum/SpectralDisplayPanel.java](src/main/java/io/github/dsheirer/spectrum/SpectralDisplayPanel.java) |
| Controller area | Swing `JPanel` | Preferred `1280x500` inside main shell | Always embedded | [src/main/java/io/github/dsheirer/controller/ControllerPanel.java](src/main/java/io/github/dsheirer/controller/ControllerPanel.java) |
| Streaming status panel | Swing `JPanel` | Preferred `880x70` | View toggle | [src/main/java/io/github/dsheirer/audio/broadcast/BroadcastStatusPanel.java](src/main/java/io/github/dsheirer/audio/broadcast/BroadcastStatusPanel.java) |
| Resource status strip | JavaFX `StatusBox` inside `JFXPanel` | Embedded strip | View toggle | [src/main/java/io/github/dsheirer/monitor/StatusBox.java](src/main/java/io/github/dsheirer/monitor/StatusBox.java) |
| Playlist Editor | JavaFX `Stage` | `1000x750` | View menu, Playlist shortcut tab, event bus | [src/main/java/io/github/dsheirer/gui/playlist/PlaylistEditor.java](src/main/java/io/github/dsheirer/gui/playlist/PlaylistEditor.java) |
| User Preferences | JavaFX `Stage` | `900x500` | View menu, event bus, nested links | [src/main/java/io/github/dsheirer/gui/preference/UserPreferencesEditor.java](src/main/java/io/github/dsheirer/gui/preference/UserPreferencesEditor.java) |
| Icon Manager | JavaFX `Stage` | `500x500` | View menu, Playlist Editor menu | [src/main/java/io/github/dsheirer/gui/icon/IconManager.java](src/main/java/io/github/dsheirer/gui/icon/IconManager.java) |
| Message Recording Viewer | JavaFX `Stage` | `1100x800` | View menu | [src/main/java/io/github/dsheirer/gui/viewer/MessageRecordingViewer.java](src/main/java/io/github/dsheirer/gui/viewer/MessageRecordingViewer.java) |
| Channel Map Editor | JavaFX `Stage` | `500x500` | Channel config editor, event bus | [src/main/java/io/github/dsheirer/gui/playlist/channelMap/ChannelMapEditor.java](src/main/java/io/github/dsheirer/gui/playlist/channelMap/ChannelMapEditor.java) |
| JMBE Library Updater | JavaFX `Stage` | `650x650` | JMBE preference flow | [src/main/java/io/github/dsheirer/jmbe/JmbeEditor.java](src/main/java/io/github/dsheirer/jmbe/JmbeEditor.java) |
| Calibration dialog | JavaFX `Dialog` | Auto-sized | Startup if calibrations are pending | [src/main/java/io/github/dsheirer/gui/preference/calibration/CalibrationDialog.java](src/main/java/io/github/dsheirer/gui/preference/calibration/CalibrationDialog.java) |
| Auto-Start Channels frame | Swing `JFrame` | `400x300` | Startup when auto-start channels exist | [src/main/java/io/github/dsheirer/controller/channel/ChannelAutoStartFrame.java](src/main/java/io/github/dsheirer/controller/channel/ChannelAutoStartFrame.java) |
| Add Recording Tuner dialog | Swing `JFrame` | `500x250` | Tuners tab | [src/main/java/io/github/dsheirer/source/tuner/recording/AddRecordingTunerDialog.java](src/main/java/io/github/dsheirer/source/tuner/recording/AddRecordingTunerDialog.java) |
| Detached tuner spectrum frame | Swing `JFrame` | `1280x600` | Per-tuner editor button | [src/main/java/io/github/dsheirer/spectrum/SpectrumFrame.java](src/main/java/io/github/dsheirer/spectrum/SpectrumFrame.java) |

### 4.2 Additional runtime popup/editor surfaces

- Filter editor popups are spawned from the Now Playing detail tabs through [src/main/java/io/github/dsheirer/module/decode/event/HistoryManagementPanel.java](src/main/java/io/github/dsheirer/module/decode/event/HistoryManagementPanel.java) and [src/main/java/io/github/dsheirer/filter/FilterEditor.java](src/main/java/io/github/dsheirer/filter/FilterEditor.java).
- Radio Reference login is a JavaFX dialog in [src/main/java/io/github/dsheirer/gui/playlist/radioreference/LoginDialog.java](src/main/java/io/github/dsheirer/gui/playlist/radioreference/LoginDialog.java).

## 5. Main Shell Layout Map

The main desktop shell is a Swing `JFrame` using `MigLayout` with one main content row and one optional status row.

```text
SDRTrunk JFrame
|- JMenuBar
|  |- File
|  |  |- Reports
|  |  |  |- Processing Diagnostic Report
|  |  |  `- Thread Dump Report
|  |  `- Exit
|  |- View
|  |  |- Playlist Editor
|  |  |- Application Log Files
|  |  |- Audio Recordings
|  |  |- Channel Event Log Files
|  |  |- Icon Manager
|  |  |- Message Recording Viewer (.bits)
|  |  |- Screen Captures
|  |  |- User Preferences
|  |  |- Tuners (dynamic submenu)
|  |  |- Disable Spectrum Waterfall
|  |  |- Show Now Playing Channel Details
|  |  |- Show Streaming Status
|  |  `- Show Resource Status
|  `- Screen Capture (camera action, Alt+C)
|- Content row 1
|  `- JideSplitPane vertical
|     |- SpectralDisplayPanel
|     |- ControllerPanel
|     `- BroadcastStatusPanel (optional)
`- Content row 2
   `- JFXPanel(StatusBox) (optional)
```

## 6. Main Shell Menu and Global Controls

### 6.1 File menu

- `Reports -> Processing Diagnostic Report`
  - Generates a processing diagnostic report through `DiagnosticMonitor` and shows a confirmation dialog.
- `Reports -> Thread Dump Report`
  - Generates a JVM thread dump report and shows a confirmation dialog.
- `Exit`
  - Triggers full shutdown, including channel shutdown, spectral cleanup, tuner stop, audio recording stop, resource monitor stop, JavaFX shutdown, and web server stop.

### 6.2 View menu

- `Playlist Editor`
- `Application Log Files`
- `Audio Recordings`
- `Channel Event Log Files`
- `Icon Manager`
- `Message Recording Viewer (.bits)`
- `Screen Captures`
- `User Preferences`
- `Tuners`
  - Dynamic submenu populated at open time from the currently available tuners.
  - Each item is a `Show: <tuner>` action that re-points the main spectral display to that tuner.
- `Disable Spectrum Waterfall`
- `Show Now Playing Channel Details`
- `Show Streaming Status`
- `Show Resource Status`

### 6.3 Top-level screen capture action

- There is a top-level camera menu item on the menu bar, not nested under `File` or `View`.
- Keyboard accelerator: `Alt+C`.
- It captures the bounds of the main frame and writes a PNG to the screen capture directory.

## 7. Main Shell Panels in Detail

### 7.1 SpectralDisplayPanel

Source: [src/main/java/io/github/dsheirer/spectrum/SpectralDisplayPanel.java](src/main/java/io/github/dsheirer/spectrum/SpectralDisplayPanel.java)

Structure:

- Outer Swing `JPanel` with `MigLayout`
- `JScrollPane`
  - `JideSplitPane` vertical
    - `JLayeredPane`
      - `SpectrumPanel`
      - `OverlayPanel`
    - `WaterfallPanel`

Behavior and interactions:

- Displays live tuner FFT and waterfall history.
- Mouse wheel changes zoom level from `0` to `6`.
- Mouse drag pans the zoom window horizontally.
- Overlay tracks cursor position and frequency.
- Waterfall can be paused.
- Right-click context menu includes:
  - channel actions for channels under the clicked frequency,
  - color settings,
  - display settings,
  - FFT width,
  - frame rate,
  - window type,
  - smoothing,
  - zoom slider,
  - disable main spectral display,
  - retarget main spectral display to another tuner.

Important nuance:

- The main shell contains one shared spectral display.
- Additional detached spectral windows are created from tuner editors via `REQUEST_NEW_SPECTRAL_DISPLAY` and [src/main/java/io/github/dsheirer/spectrum/SpectrumFrame.java](src/main/java/io/github/dsheirer/spectrum/SpectrumFrame.java).

### 7.2 ControllerPanel

Source: [src/main/java/io/github/dsheirer/controller/ControllerPanel.java](src/main/java/io/github/dsheirer/controller/ControllerPanel.java)

Structure:

- Swing `JPanel` with `MigLayout`
- First row: `AudioPanel`
- Second row: `JideTabbedPane`
  - `Now Playing`
  - `Map`
  - `Tuners`
  - `Playlist Editor`

Important nuance:

- The `Playlist Editor` tab is not a real embedded editor view.
- Selecting that tab immediately posts `ViewPlaylistRequest` and opens or focuses the external JavaFX playlist window.

### 7.3 AudioPanel

Sources:

- [src/main/java/io/github/dsheirer/audio/playback/AudioPanel.java](src/main/java/io/github/dsheirer/audio/playback/AudioPanel.java)
- [src/main/java/io/github/dsheirer/audio/playback/AudioChannelsPanel.java](src/main/java/io/github/dsheirer/audio/playback/AudioChannelsPanel.java)

Layout:

- Black strip using `MigLayout`
- Left: mute button
- Right: `AudioChannelsPanel`

AudioChannelsPanel layout:

- One or more `AudioChannelPanel` lanes separated by vertical separators.
- If only one real audio channel exists, a placeholder empty channel panel is added so the strip keeps a balanced width.

Interactions:

- Right-click opens a popup with:
  - `Audio Playback Device ...` which routes into user preferences,
  - optional volume slider if the current audio output exposes a gain control.

### 7.4 Now Playing tab

Sources:

- [src/main/java/io/github/dsheirer/channel/metadata/NowPlayingPanel.java](src/main/java/io/github/dsheirer/channel/metadata/NowPlayingPanel.java)
- [src/main/java/io/github/dsheirer/channel/metadata/ChannelMetadataPanel.java](src/main/java/io/github/dsheirer/channel/metadata/ChannelMetadataPanel.java)
- [src/main/java/io/github/dsheirer/channel/details/ChannelDetailPanel.java](src/main/java/io/github/dsheirer/channel/details/ChannelDetailPanel.java)
- [src/main/java/io/github/dsheirer/module/decode/event/DecodeEventPanel.java](src/main/java/io/github/dsheirer/module/decode/event/DecodeEventPanel.java)
- [src/main/java/io/github/dsheirer/module/decode/event/MessageActivityPanel.java](src/main/java/io/github/dsheirer/module/decode/event/MessageActivityPanel.java)
- [src/main/java/io/github/dsheirer/gui/channel/ChannelSpectrumPanel.java](src/main/java/io/github/dsheirer/gui/channel/ChannelSpectrumPanel.java)

Layout:

- `JideSplitPane` vertical
  - Top: `ChannelMetadataPanel`
  - Bottom: optional `JideTabbedPane` of detail views

Detail tabs can be hidden globally with `View -> Show Now Playing Channel Details`.

#### ChannelMetadataPanel

- Swing table of active/decoding channels.
- Columns are defined by [src/main/java/io/github/dsheirer/channel/metadata/ChannelMetadataModel.java](src/main/java/io/github/dsheirer/channel/metadata/ChannelMetadataModel.java):
  - `Status`
  - `Decoder`
  - `From`
  - `Alias`
  - `To`
  - `Alias`
  - `Channel`
  - `Frequency`
  - `Channel Name`

Display behavior:

- State column is color coded by channel state.
- Alias columns can show icon + text + display color.
- Talkgroup/radio formatting respects user preferences.
- Right-click on a selected row offers `View/Edit: <channel>` and routes into the Playlist Editor channel tab.

Selection wiring:

- Selecting a row broadcasts the associated `ProcessingChain` to all detail tabs.

#### Details tab

- Top info strip: `System`, `Site`, `Channel Name`, `Refresh` button.
- Body: scrollable text area with activity summary text collected from decoder states.

#### Events tab

- Top: `HistoryManagementPanel`
  - `Filters` button opens a standalone `FilterEditor` frame.
  - `Clear` button clears history.
  - history-size slider controls retained history size.
- Bottom: scrollable event table with custom renderers for timestamps, duration, identifiers, aliases, channel, and frequency.

#### Messages tab

- Same top `HistoryManagementPanel` pattern as the Events tab.
- Bottom: scrollable message table bound to message history from the selected processing chain.
- Uses decoder-derived message filters.

#### Channel tab

- Left side:
  - channel spectrum title strip,
  - carrier offset label,
  - noise floor spinner,
  - FFT graph with frequency overlay.
- Right side changes based on decoder type:
  - `NBFMDecoder` -> JavaFX `NoiseSquelchView`
  - `AMDecoder` -> Swing `SignalPowerView`
  - `FeedbackDecoder` -> JavaFX `SymbolView`
- FFT processing is only enabled while this tab is visible.

### 7.5 Map tab

Source: [src/main/java/io/github/dsheirer/map/MapPanel.java](src/main/java/io/github/dsheirer/map/MapPanel.java)

Layout:

- `JSplitPane` horizontal, divider at `300`
- Left control pane:
  - plotted tracks table
  - zoom spinner
  - `Center on Selection` checkbox
  - `Delete`, `Delete All`, `Clear Map`
  - `Replot All`, `Follow`, followed-entity label
  - track history length combo box
  - selected system label
  - track history table
- Right pane:
  - `JXMapViewer` using OpenStreetMap tiles

Behavior:

- Map panning and zooming are interactive.
- The left side is both a selection/control surface and a history inspector.
- Follow/center state changes how the map recenters on track updates.

### 7.6 Tuners tab

Sources:

- [src/main/java/io/github/dsheirer/source/tuner/ui/TunerViewPanel.java](src/main/java/io/github/dsheirer/source/tuner/ui/TunerViewPanel.java)
- [src/main/java/io/github/dsheirer/source/tuner/ui/DiscoveredTunerEditor.java](src/main/java/io/github/dsheirer/source/tuner/ui/DiscoveredTunerEditor.java)
- [src/main/java/io/github/dsheirer/source/tuner/ui/TunerEditor.java](src/main/java/io/github/dsheirer/source/tuner/ui/TunerEditor.java)

Layout:

- `JideSplitPane` horizontal with roughly 50/50 proportions
- Left pane:
  - discovered tuners table in a scroll pane
  - button row: `Add Recording Tuner`, `Remove Recording Tuner`
- Right pane:
  - scrollable `DiscoveredTunerEditor`
  - resolves to a device-specific editor from `TunerFactory`

Discovered tuner table columns are defined in [src/main/java/io/github/dsheirer/source/tuner/ui/DiscoveredTunerModel.java](src/main/java/io/github/dsheirer/source/tuner/ui/DiscoveredTunerModel.java):

- `Status`
- `Class`
- `Type`
- `Frequency`
- `Channels`

Interactions:

- Single-selection table drives the editor pane.
- Right-click on a tuner row offers `Log Tuner State`.
- `Remove Recording Tuner` is only enabled for recording tuners.
- Device-specific tuner editors expose at least:
  - `View Spectrum`
  - `New Spectrum Display`
  - enable/disable actions
  - restart-on-error actions where applicable
  - device-specific controls such as frequency extents and gain/sample settings.

### 7.7 BroadcastStatusPanel

Source: [src/main/java/io/github/dsheirer/audio/broadcast/BroadcastStatusPanel.java](src/main/java/io/github/dsheirer/audio/broadcast/BroadcastStatusPanel.java)

Layout:

- Simple `JTable` in a scroll pane.
- The main shell disables direct interaction with the table.

Columns are defined in [src/main/java/io/github/dsheirer/audio/broadcast/BroadcastModel.java](src/main/java/io/github/dsheirer/audio/broadcast/BroadcastModel.java):

- `Stream Type`
- `Name`
- `Status`
- `Queued`
- `Streamed/Uploaded`
- `Aged Off`
- `Upload Error`

Rendering:

- Server type column shows an icon and label.
- Status column is color-coded:
  - green for connected,
  - yellow for invalid settings/network unavailable,
  - red for error states,
  - gray for disabled.

### 7.8 Resource status strip

Source: [src/main/java/io/github/dsheirer/monitor/StatusBox.java](src/main/java/io/github/dsheirer/monitor/StatusBox.java)

The JavaFX `StatusBox` is embedded into Swing through `JFXPanel` and shows:

- CPU usage
- allocated memory
- used Java memory
- event log storage usage and file size
- recording storage usage and file size

## 8. Secondary JavaFX Editors and Dialogs

### 8.1 Playlist Editor

Source: [src/main/java/io/github/dsheirer/gui/playlist/PlaylistEditor.java](src/main/java/io/github/dsheirer/gui/playlist/PlaylistEditor.java)

Container:

- JavaFX `BorderPane`
- Top: `MenuBar`
- Center: `TabPane`

Menu bar:

- `File -> Close`
- `View -> Icon Manager`
- `View -> User Preferences`
- `Screenshot` pseudo-menu that immediately captures the whole scene to PNG

Tabs:

- `Playlists`
- `Channels`
- `Aliases`
- `Streaming`
- `Radio Reference`

Request routing:

- `PlaylistEditorRequest` can focus the editor and preselect the `Aliases` or `Channels` tab when invoked from elsewhere in the application.

#### Playlists tab

Source: [src/main/java/io/github/dsheirer/gui/playlist/manager/PlaylistManagerEditor.java](src/main/java/io/github/dsheirer/gui/playlist/manager/PlaylistManagerEditor.java)

Layout:

- `HBox`
  - playlist table
  - vertical button box

Buttons:

- `Select`
- `New`
- `Add`
- `Remove`
- `Clone`
- `Delete`

Behavior:

- Double-click selects a playlist as the current live playlist.
- If the selected playlist has auto-start channels, the user is prompted to auto-start them.

#### Channels tab

Sources:

- [src/main/java/io/github/dsheirer/gui/playlist/channel/ChannelEditor.java](src/main/java/io/github/dsheirer/gui/playlist/channel/ChannelEditor.java)
- [src/main/java/io/github/dsheirer/gui/playlist/channel/ChannelConfigurationEditor.java](src/main/java/io/github/dsheirer/gui/playlist/channel/ChannelConfigurationEditor.java)

Layout:

- JavaFX `SplitPane` vertical
- Top section:
  - search field
  - view segmented buttons: `All`, `Playing`, `Auto-Start`
  - channel table
  - side button box with `New`, `Clone`, `Delete`
- Bottom section:
  - protocol-specific channel configuration editor

Table columns:

- `System`
- `Site`
- `Name`
- `Frequency`
- `Protocol`
- `Playing`
- `Auto-Start`

Shared channel editor shell:

- top metadata form for system/site/name/alias list/auto-start state,
- play/stop and save/reset controls,
- scrollable titled-pane area for source/decoder/aux decoder/event log/record configuration sections.

Protocol-specific channel editors available through the factory:

- [src/main/java/io/github/dsheirer/gui/playlist/channel/AMConfigurationEditor.java](src/main/java/io/github/dsheirer/gui/playlist/channel/AMConfigurationEditor.java)
- [src/main/java/io/github/dsheirer/gui/playlist/channel/DMRConfigurationEditor.java](src/main/java/io/github/dsheirer/gui/playlist/channel/DMRConfigurationEditor.java)
- [src/main/java/io/github/dsheirer/gui/playlist/channel/LTRConfigurationEditor.java](src/main/java/io/github/dsheirer/gui/playlist/channel/LTRConfigurationEditor.java)
- [src/main/java/io/github/dsheirer/gui/playlist/channel/LTRNetConfigurationEditor.java](src/main/java/io/github/dsheirer/gui/playlist/channel/LTRNetConfigurationEditor.java)
- [src/main/java/io/github/dsheirer/gui/playlist/channel/MPT1327ConfigurationEditor.java](src/main/java/io/github/dsheirer/gui/playlist/channel/MPT1327ConfigurationEditor.java)
- [src/main/java/io/github/dsheirer/gui/playlist/channel/NBFMConfigurationEditor.java](src/main/java/io/github/dsheirer/gui/playlist/channel/NBFMConfigurationEditor.java)
- [src/main/java/io/github/dsheirer/gui/playlist/channel/P25P1ConfigurationEditor.java](src/main/java/io/github/dsheirer/gui/playlist/channel/P25P1ConfigurationEditor.java)
- [src/main/java/io/github/dsheirer/gui/playlist/channel/P25P2ConfigurationEditor.java](src/main/java/io/github/dsheirer/gui/playlist/channel/P25P2ConfigurationEditor.java)
- [src/main/java/io/github/dsheirer/gui/playlist/channel/PassportConfigurationEditor.java](src/main/java/io/github/dsheirer/gui/playlist/channel/PassportConfigurationEditor.java)
- [src/main/java/io/github/dsheirer/gui/playlist/channel/UnknownConfigurationEditor.java](src/main/java/io/github/dsheirer/gui/playlist/channel/UnknownConfigurationEditor.java)

#### Aliases tab

Sources:

- [src/main/java/io/github/dsheirer/gui/playlist/alias/AliasEditor.java](src/main/java/io/github/dsheirer/gui/playlist/alias/AliasEditor.java)
- [src/main/java/io/github/dsheirer/gui/playlist/alias/AliasConfigurationEditor.java](src/main/java/io/github/dsheirer/gui/playlist/alias/AliasConfigurationEditor.java)
- [src/main/java/io/github/dsheirer/gui/playlist/alias/AliasViewByIdentifierEditor.java](src/main/java/io/github/dsheirer/gui/playlist/alias/AliasViewByIdentifierEditor.java)
- [src/main/java/io/github/dsheirer/gui/playlist/alias/AliasViewByRecordingEditor.java](src/main/java/io/github/dsheirer/gui/playlist/alias/AliasViewByRecordingEditor.java)

Top-level tabs inside the Aliases section:

- `View By:` disabled label tab
- `Alias`
- `Identifier`
- `Record`

`Alias` sub-tab layout:

- Vertical split
- Top:
  - alias-list selector
  - alias-list management buttons
  - search field
  - alias table
  - side button box for alias CRUD and move operations
- Bottom:
  - switches between single-item `AliasItemEditor` and `AliasBulkEditor` depending on selection count

`Identifier` sub-tab layout:

- Top filter grid:
  - alias list combo box
  - identifier type combo box
- Bottom:
  - table of identifier-to-alias mappings
  - `View Alias` button

`Record` sub-tab layout:

- Top filters:
  - alias list combo box
  - search field
- Bottom:
  - left table: `Don't Record Audio`
  - center transfer button column
  - right table: `Record Audio`

Dynamic identifier editors available under `AliasItemEditor`:

- [src/main/java/io/github/dsheirer/gui/playlist/alias/identifier/DcsEditor.java](src/main/java/io/github/dsheirer/gui/playlist/alias/identifier/DcsEditor.java)
- [src/main/java/io/github/dsheirer/gui/playlist/alias/identifier/EsnEditor.java](src/main/java/io/github/dsheirer/gui/playlist/alias/identifier/EsnEditor.java)
- [src/main/java/io/github/dsheirer/gui/playlist/alias/identifier/LojackEditor.java](src/main/java/io/github/dsheirer/gui/playlist/alias/identifier/LojackEditor.java)
- [src/main/java/io/github/dsheirer/gui/playlist/alias/identifier/P25FullyQualifiedRadioIdEditor.java](src/main/java/io/github/dsheirer/gui/playlist/alias/identifier/P25FullyQualifiedRadioIdEditor.java)
- [src/main/java/io/github/dsheirer/gui/playlist/alias/identifier/P25FullyQualifiedTalkgroupEditor.java](src/main/java/io/github/dsheirer/gui/playlist/alias/identifier/P25FullyQualifiedTalkgroupEditor.java)
- [src/main/java/io/github/dsheirer/gui/playlist/alias/identifier/RadioIdEditor.java](src/main/java/io/github/dsheirer/gui/playlist/alias/identifier/RadioIdEditor.java)
- [src/main/java/io/github/dsheirer/gui/playlist/alias/identifier/RadioIdRangeEditor.java](src/main/java/io/github/dsheirer/gui/playlist/alias/identifier/RadioIdRangeEditor.java)
- [src/main/java/io/github/dsheirer/gui/playlist/alias/identifier/TalkgroupEditor.java](src/main/java/io/github/dsheirer/gui/playlist/alias/identifier/TalkgroupEditor.java)
- [src/main/java/io/github/dsheirer/gui/playlist/alias/identifier/TalkgroupRangeEditor.java](src/main/java/io/github/dsheirer/gui/playlist/alias/identifier/TalkgroupRangeEditor.java)
- [src/main/java/io/github/dsheirer/gui/playlist/alias/identifier/TonesEditor.java](src/main/java/io/github/dsheirer/gui/playlist/alias/identifier/TonesEditor.java)
- [src/main/java/io/github/dsheirer/gui/playlist/alias/identifier/UnitStatusEditor.java](src/main/java/io/github/dsheirer/gui/playlist/alias/identifier/UnitStatusEditor.java)
- [src/main/java/io/github/dsheirer/gui/playlist/alias/identifier/UserStatusEditor.java](src/main/java/io/github/dsheirer/gui/playlist/alias/identifier/UserStatusEditor.java)
- plus empty/unrecognized fallbacks.

Dynamic action editors available under `AliasItemEditor`:

- [src/main/java/io/github/dsheirer/gui/playlist/alias/action/BeepEditor.java](src/main/java/io/github/dsheirer/gui/playlist/alias/action/BeepEditor.java)
- [src/main/java/io/github/dsheirer/gui/playlist/alias/action/ClipEditor.java](src/main/java/io/github/dsheirer/gui/playlist/alias/action/ClipEditor.java)
- [src/main/java/io/github/dsheirer/gui/playlist/alias/action/ScriptEditor.java](src/main/java/io/github/dsheirer/gui/playlist/alias/action/ScriptEditor.java)
- plus empty/unrecognized fallbacks.

#### Streaming tab

Sources:

- [src/main/java/io/github/dsheirer/gui/playlist/streaming/StreamingEditor.java](src/main/java/io/github/dsheirer/gui/playlist/streaming/StreamingEditor.java)
- [src/main/java/io/github/dsheirer/gui/playlist/streaming/StreamAliasSelectionEditor.java](src/main/java/io/github/dsheirer/gui/playlist/streaming/StreamAliasSelectionEditor.java)

Layout:

- Vertical `SplitPane`
- Top:
  - configured-stream table
  - note label when Radio Reference / Broadcastify is unavailable
  - side button box with `New`, `Delete`, `Refresh`
- Bottom:
  - `TabPane`
    - `Configuration`
    - `Aliases`

Behavior:

- `New` is populated on demand from:
  - available Broadcastify feeds for the logged-in account,
  - supported non-Broadcastify server types.
- The active editor is selected dynamically by broadcast server type.

Streaming editor family:

- [src/main/java/io/github/dsheirer/gui/playlist/streaming/BroadcastifyCallEditor.java](src/main/java/io/github/dsheirer/gui/playlist/streaming/BroadcastifyCallEditor.java)
- [src/main/java/io/github/dsheirer/gui/playlist/streaming/BroadcastifyStreamEditor.java](src/main/java/io/github/dsheirer/gui/playlist/streaming/BroadcastifyStreamEditor.java)
- [src/main/java/io/github/dsheirer/gui/playlist/streaming/IcecastHTTPStreamEditor.java](src/main/java/io/github/dsheirer/gui/playlist/streaming/IcecastHTTPStreamEditor.java)
- [src/main/java/io/github/dsheirer/gui/playlist/streaming/IcecastStreamEditor.java](src/main/java/io/github/dsheirer/gui/playlist/streaming/IcecastStreamEditor.java)
- [src/main/java/io/github/dsheirer/gui/playlist/streaming/IcecastTCPStreamEditor.java](src/main/java/io/github/dsheirer/gui/playlist/streaming/IcecastTCPStreamEditor.java)
- [src/main/java/io/github/dsheirer/gui/playlist/streaming/RdioScannerEditor.java](src/main/java/io/github/dsheirer/gui/playlist/streaming/RdioScannerEditor.java)
- [src/main/java/io/github/dsheirer/gui/playlist/streaming/ShoutcastV1StreamEditor.java](src/main/java/io/github/dsheirer/gui/playlist/streaming/ShoutcastV1StreamEditor.java)
- [src/main/java/io/github/dsheirer/gui/playlist/streaming/ShoutcastV2StreamEditor.java](src/main/java/io/github/dsheirer/gui/playlist/streaming/ShoutcastV2StreamEditor.java)
- plus `UnknownStreamEditor` fallback.

#### Radio Reference tab

Source: [src/main/java/io/github/dsheirer/gui/playlist/radioreference/RadioReferenceEditor.java](src/main/java/io/github/dsheirer/gui/playlist/radioreference/RadioReferenceEditor.java)

Layout:

- `BorderPane`
- Top VBox:
  - credential/status row
  - country/state/county selector grid
- Center `TabPane`:
  - `County Trunked Systems`
  - `State Trunked Systems`
  - `County Agencies`
  - `State Agencies`
  - `National Agencies`

Behavior:

- The whole editor disables itself until a premium Radio Reference account is available.
- Tab titles update with counts.
- Country/state/county selection drives which agency/system editors are populated.

Supporting editor family under this tab:

- [src/main/java/io/github/dsheirer/gui/playlist/radioreference/AgencyEditor.java](src/main/java/io/github/dsheirer/gui/playlist/radioreference/AgencyEditor.java)
- [src/main/java/io/github/dsheirer/gui/playlist/radioreference/AgencyFrequencyEditor.java](src/main/java/io/github/dsheirer/gui/playlist/radioreference/AgencyFrequencyEditor.java)
- [src/main/java/io/github/dsheirer/gui/playlist/radioreference/SystemEditor.java](src/main/java/io/github/dsheirer/gui/playlist/radioreference/SystemEditor.java)
- [src/main/java/io/github/dsheirer/gui/playlist/radioreference/SiteEditor.java](src/main/java/io/github/dsheirer/gui/playlist/radioreference/SiteEditor.java)
- [src/main/java/io/github/dsheirer/gui/playlist/radioreference/FrequencyEditor.java](src/main/java/io/github/dsheirer/gui/playlist/radioreference/FrequencyEditor.java)
- [src/main/java/io/github/dsheirer/gui/playlist/radioreference/TalkgroupEditor.java](src/main/java/io/github/dsheirer/gui/playlist/radioreference/TalkgroupEditor.java)
- [src/main/java/io/github/dsheirer/gui/playlist/radioreference/SystemSiteSelectionEditor.java](src/main/java/io/github/dsheirer/gui/playlist/radioreference/SystemSiteSelectionEditor.java)
- [src/main/java/io/github/dsheirer/gui/playlist/radioreference/SystemTalkgroupSelectionEditor.java](src/main/java/io/github/dsheirer/gui/playlist/radioreference/SystemTalkgroupSelectionEditor.java)

### 8.2 User Preferences Editor

Sources:

- [src/main/java/io/github/dsheirer/gui/preference/UserPreferencesEditor.java](src/main/java/io/github/dsheirer/gui/preference/UserPreferencesEditor.java)
- [src/main/java/io/github/dsheirer/gui/preference/PreferenceEditorFactory.java](src/main/java/io/github/dsheirer/gui/preference/PreferenceEditorFactory.java)

Layout:

- `BorderPane`
- Top: `MenuBar`
  - `File -> Close`
  - `View -> Playlist Editor`
- Center: `HBox`
  - left `TreeView` for category navigation
  - right `VBox` containing the active editor and a bottom `Ok` button row

Category tree:

- `Application`
- `Audio`
  - Call Management
  - MP3
  - Playback/Tones
  - Record
- `CPU`
  - Vector Calibration
- `Decoder`
  - JMBE Audio Library
- `Display`
  - Channel Events
  - Talkgroup & Radio ID
- `File Storage`
  - Directories
- `Source`
  - Tuners

Editor classes selected through the factory:

- [src/main/java/io/github/dsheirer/gui/preference/application/ApplicationPreferenceEditor.java](src/main/java/io/github/dsheirer/gui/preference/application/ApplicationPreferenceEditor.java)
- [src/main/java/io/github/dsheirer/gui/preference/call/CallManagementPreferenceEditor.java](src/main/java/io/github/dsheirer/gui/preference/call/CallManagementPreferenceEditor.java)
- [src/main/java/io/github/dsheirer/gui/preference/mp3/MP3PreferenceEditor.java](src/main/java/io/github/dsheirer/gui/preference/mp3/MP3PreferenceEditor.java)
- [src/main/java/io/github/dsheirer/gui/preference/playback/PlaybackPreferenceEditor.java](src/main/java/io/github/dsheirer/gui/preference/playback/PlaybackPreferenceEditor.java)
- [src/main/java/io/github/dsheirer/gui/preference/record/RecordPreferenceEditor.java](src/main/java/io/github/dsheirer/gui/preference/record/RecordPreferenceEditor.java)
- [src/main/java/io/github/dsheirer/gui/preference/calibration/VectorCalibrationPreferenceEditor.java](src/main/java/io/github/dsheirer/gui/preference/calibration/VectorCalibrationPreferenceEditor.java)
- [src/main/java/io/github/dsheirer/gui/preference/decoder/JmbeLibraryPreferenceEditor.java](src/main/java/io/github/dsheirer/gui/preference/decoder/JmbeLibraryPreferenceEditor.java)
- [src/main/java/io/github/dsheirer/gui/preference/DecodeEventViewPreferenceEditor.java](src/main/java/io/github/dsheirer/gui/preference/DecodeEventViewPreferenceEditor.java)
- [src/main/java/io/github/dsheirer/gui/preference/TalkgroupFormatPreferenceEditor.java](src/main/java/io/github/dsheirer/gui/preference/TalkgroupFormatPreferenceEditor.java)
- [src/main/java/io/github/dsheirer/gui/preference/directory/DirectoryPreferenceEditor.java](src/main/java/io/github/dsheirer/gui/preference/directory/DirectoryPreferenceEditor.java)
- [src/main/java/io/github/dsheirer/gui/preference/tuner/TunerPreferenceEditor.java](src/main/java/io/github/dsheirer/gui/preference/tuner/TunerPreferenceEditor.java)

Notable specialized preference surfaces:

- `VectorCalibrationPreferenceEditor`
  - grid of SIMD/calibration controls,
  - `Calibrate` and `Reset All Calibrations` buttons,
  - progress bar,
  - live console area.
- `JmbeLibraryPreferenceEditor`
  - can route into the separate `JmbeEditor` updater window.

### 8.3 Icon Manager

Source: [src/main/java/io/github/dsheirer/gui/icon/IconManager.java](src/main/java/io/github/dsheirer/gui/icon/IconManager.java)

Layout:

- `Accordion`
  - content pane
  - editor pane

Content pane:

- icon table
- side button box:
  - `Add`
  - `Edit`
  - `Delete`
  - `Set As Default`

Editor pane:

- `GridPane` form for icon name and file path
- save/cancel/file picker controls

### 8.4 Message Recording Viewer

Source: [src/main/java/io/github/dsheirer/gui/viewer/MessageRecordingViewer.java](src/main/java/io/github/dsheirer/gui/viewer/MessageRecordingViewer.java)

Layout:

- `VBox`
  - `MenuBar`
  - `TabPane`

Menu:

- `File -> New Viewer ...`
  - `DMR`
  - `P25 Phase 1`
  - `P25 Phase 2`
- `File -> Exit`

Default tabs:

- one DMR viewer
- one P25 Phase 1 viewer
- one P25 Phase 2 viewer

Viewer tabs are renameable by double-click or right-click on the tab label.

Supporting viewer surfaces in this package:

- [src/main/java/io/github/dsheirer/gui/viewer/DmrViewer.java](src/main/java/io/github/dsheirer/gui/viewer/DmrViewer.java)
- [src/main/java/io/github/dsheirer/gui/viewer/P25P1Viewer.java](src/main/java/io/github/dsheirer/gui/viewer/P25P1Viewer.java)
- [src/main/java/io/github/dsheirer/gui/viewer/P25P2Viewer.java](src/main/java/io/github/dsheirer/gui/viewer/P25P2Viewer.java)
- [src/main/java/io/github/dsheirer/gui/viewer/MessagePackageViewer.java](src/main/java/io/github/dsheirer/gui/viewer/MessagePackageViewer.java)
- [src/main/java/io/github/dsheirer/gui/viewer/symbol/SymbolViewerFX.java](src/main/java/io/github/dsheirer/gui/viewer/symbol/SymbolViewerFX.java)
- [src/main/java/io/github/dsheirer/gui/viewer/sync/SyncResultsViewer.java](src/main/java/io/github/dsheirer/gui/viewer/sync/SyncResultsViewer.java)

### 8.5 Channel Map Editor

Source: [src/main/java/io/github/dsheirer/gui/playlist/channelMap/ChannelMapEditor.java](src/main/java/io/github/dsheirer/gui/playlist/channelMap/ChannelMapEditor.java)

Top-level layout:

- JavaFX `SplitPane` vertical
- top section:
  - channel map list view
  - side buttons `New Map`, `Clone Map`, `Delete Map`, `Help`
- middle section:
  - nested `MapEditor`
- bottom section:
  - grid of selected range fields: first channel, last channel, base frequency, step size

Nested editor behavior includes save/reset and range add/delete controls.

### 8.6 JMBE Library Updater

Source: [src/main/java/io/github/dsheirer/jmbe/JmbeEditor.java](src/main/java/io/github/dsheirer/jmbe/JmbeEditor.java)

Layout:

- `VBox`
  - top `GridPane` summary:
    - current version
    - target version
    - library path
    - `Change Directory ...`
  - separator
  - `Create Library` button
  - console text area

Behavior:

- warns about patent/licensing implications before creating the library,
- downloads/builds through `JmbeCreator`,
- updates preferences on success,
- closes itself through a `JmbeEditorRequest(true)` event.

### 8.7 Calibration dialog and calibration editor

Sources:

- [src/main/java/io/github/dsheirer/gui/preference/calibration/CalibrationDialog.java](src/main/java/io/github/dsheirer/gui/preference/calibration/CalibrationDialog.java)
- [src/main/java/io/github/dsheirer/gui/preference/calibration/VectorCalibrationPreferenceEditor.java](src/main/java/io/github/dsheirer/gui/preference/calibration/VectorCalibrationPreferenceEditor.java)

Calibration dialog:

- startup prompt explaining CPU vector calibration,
- `Do not show again` checkbox,
- `Calibrate` and `Cancel` buttons.

Calibration preference editor:

- full calibration control center with progress bar and console,
- can also be launched programmatically via `CalibrateRequest`.

## 9. Swing Dialogs and Auxiliary Frames

### 9.1 Auto-Start Channels frame

Source: [src/main/java/io/github/dsheirer/controller/channel/ChannelAutoStartFrame.java](src/main/java/io/github/dsheirer/controller/channel/ChannelAutoStartFrame.java)

Layout:

- countdown label
- table of auto-start channels
- `Start Now`
- `Cancel`

Behavior:

- starts a scheduled countdown,
- starts channels once the timer expires,
- closing the window cancels the auto-start.

### 9.2 Add Recording Tuner dialog

Source: [src/main/java/io/github/dsheirer/source/tuner/recording/AddRecordingTunerDialog.java](src/main/java/io/github/dsheirer/source/tuner/recording/AddRecordingTunerDialog.java)

Layout:

- file picker row
- selected recording label
- frequency text field
- `Add`
- `Cancel`

Behavior:

- accepts only `.wav` recordings,
- attempts to infer frequency from the filename when possible,
- creates a `RecordingTunerConfiguration` and registers a new discovered recording tuner.

### 9.3 Detached SpectrumFrame

Source: [src/main/java/io/github/dsheirer/spectrum/SpectrumFrame.java](src/main/java/io/github/dsheirer/spectrum/SpectrumFrame.java)

Layout:

- one full-window `SpectralDisplayPanel`

Behavior:

- opened from `TunerEditor -> New Spectrum Display`,
- disposed when its window closes,
- uses the selected tuner name in the frame title.

## 10. Runtime vs Diagnostic or Standalone Surfaces

### 10.1 Clearly runtime-integrated

- Main shell and its embedded panels
- Playlist Editor
- User Preferences
- Icon Manager
- Message Recording Viewer
- Channel Map Editor
- JMBE Library Updater
- Calibration dialog
- Auto-Start Channels frame
- Add Recording Tuner dialog
- Detached SpectrumFrame
- FilterEditor popups from history panels

### 10.2 Standalone or developer-oriented viewers present in the repository

These exist as real UI classes but are not wired into the main shell menus discovered in the desktop startup path:

- [src/main/java/io/github/dsheirer/gui/channelizer/ChannelizerViewer.java](src/main/java/io/github/dsheirer/gui/channelizer/ChannelizerViewer.java)
- [src/main/java/io/github/dsheirer/gui/channelizer/ChannelizerViewer2.java](src/main/java/io/github/dsheirer/gui/channelizer/ChannelizerViewer2.java)
- [src/main/java/io/github/dsheirer/gui/channelizer/HeterodyneChannelizerViewer.java](src/main/java/io/github/dsheirer/gui/channelizer/HeterodyneChannelizerViewer.java)
- [src/main/java/io/github/dsheirer/gui/channelizer/SynthesizerViewer.java](src/main/java/io/github/dsheirer/gui/channelizer/SynthesizerViewer.java)
- [src/main/java/io/github/dsheirer/gui/squelch/NoiseSquelchTestApplication.java](src/main/java/io/github/dsheirer/gui/squelch/NoiseSquelchTestApplication.java)
- [src/main/java/io/github/dsheirer/gui/playlist/PlaylistEditorApplication.java](src/main/java/io/github/dsheirer/gui/playlist/PlaylistEditorApplication.java)
- [src/main/java/io/github/dsheirer/dsp/filter/design/FilterViewer.java](src/main/java/io/github/dsheirer/dsp/filter/design/FilterViewer.java)
- [src/main/java/io/github/dsheirer/module/decode/event/ActivitySummaryFrame.java](src/main/java/io/github/dsheirer/module/decode/event/ActivitySummaryFrame.java)

### 10.3 A dormant helper worth noting

- [src/main/java/io/github/dsheirer/gui/RecentFilesMenu.java](src/main/java/io/github/dsheirer/gui/RecentFilesMenu.java) exists as a reusable JavaFX `Menu` helper, but no references were found in `src/main/java` during this pass.

## 11. Event and Navigation Wiring

Important navigation patterns in the desktop GUI:

- Main window `View -> Playlist Editor` posts `ViewPlaylistRequest`.
- `ControllerPanel` playlist shortcut tab also posts `ViewPlaylistRequest`.
- `PlaylistEditor` can route incoming requests directly into the `Channels` or `Aliases` tab.
- `ChannelMetadataPanel` right-click routes a selected live channel into the Playlist Editor channel tab.
- `AudioPanel` right-click routes into the playback preferences editor.
- `ChannelConfigurationEditor` can route to the JMBE preferences editor.
- `MPT1327ConfigurationEditor` can route into Channel Map Editor.
- JMBE preference/editor flow routes through `JmbeEditorRequest`.

This means the GUI is not only window-based. It is also request-based, with many surfaces acting as launchers into deeper editors rather than embedding everything directly.

## 12. Practical Findings

The most important structural facts about the desktop GUI are:

1. The desktop UI is intentionally split between a fast operational Swing shell and heavier JavaFX configuration editors.
2. The `Playlist Editor` is conceptually central, but it is always an external JavaFX stage rather than part of the main Swing workspace.
3. The `Now Playing` tab is the densest runtime operations surface because it fans a selected live `ProcessingChain` into four separate detail views.
4. Spectrum viewing exists in two forms:
   - the shared main spectral display,
   - additional detached spectrum frames from tuner editors.
5. Much of the apparent complexity comes from factory-selected editor families rather than one enormous class per domain.
6. State persistence is built into both Swing and JavaFX layers, so the GUI tries to reopen with familiar sizes, locations, and visibility toggles.

---

## Change Log

| Version | Date | Notes |
|---|---|---|
| 1.0.0 | 2026-04-04 | Initial metadata entry. Update `lastUpdated` and bump version when major refactors change tracked file paths or GUI structure. |
