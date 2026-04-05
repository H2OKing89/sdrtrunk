# Desktop GUI vs Web Frontend Comparison

## Bottom Line

The web frontend should preserve the desktop's domain model and workflows while replacing its window-based UI patterns.

It should mirror the desktop application's **domain model, workflow priorities, and operational depth**, but it should not copy the desktop's **window choreography, menu structure, split-pane density, or editor-launch mechanics**. The desktop GUI is a Swing shell with JavaFX editor windows; the web should preserve the same operator mental model without pretending the browser is a desktop window manager.

The current web frontend is directionally correct in several places, but a few surfaces are still out of place because they translate rich operational/editor workflows into passive list pages or overly generic forms.

## What The Web Should Mirror Closely

- The same top-level concepts: monitoring, tuners, channels, aliases, broadcasts, maps, playlists, settings, diagnostics, and integrations.
- The same terminology and entity relationships so an sdrtrunk operator does not have to learn a second product model.
- The same workflow hierarchy: live monitoring first, then drill-down into channel/tuner/config editors when action is needed.
- The same editing depth for core operational objects, especially channels, tuners, aliases, and broadcast configurations.
- The same cross-links between related things: tuner to spectrum, channel to runtime detail, alias list to matching entities, broadcast to alias assignment.

## What The Web Should Intentionally Not Mirror

- Detached JavaFX editor windows.
- Desktop menu-bar navigation.
- Dense multi-pane compositions designed around a large fixed desktop window.
- Modal startup/configuration flows that depend on local OS affordances.
- Utility windows and diagnostics popouts that only make sense in a native desktop shell.

In practice, the web should use route-based detail pages, grouped navigation, responsive layouts, and browser-native flows for uploads/downloads and external resources.

## Areas Where The Current Web Translation Works Well

### Dashboard

The dashboard is a good web-native addition. The desktop lands users directly in the operational shell; the web benefits from a summary landing page because browser sessions are more intermittent and more likely to be reopened mid-stream.

### Monitoring / Channel Drill-Down

The monitoring route and the dedicated channel detail page are good translations of the desktop's Now Playing plus detail-panel model. The key point is that the web preserves runtime visibility and gives channels a focused detail route instead of trying to recreate nested Swing tabs.

### Settings

The route-based settings sections are healthier than trying to reproduce the JavaFX preference tree literally. This is a good example of preserving coverage while changing the presentation model.

### Full-Page Map And Spectrum

The map and spectrum pages make sense as dedicated browser views. They preserve the desktop operational concepts without inheriting desktop split-pane constraints.

## Areas That Feel Out Of Place Or Too Shallow

### 1. Tuners Are Presented As A Passive Inventory Instead Of An Operational Surface (Major)

This is the clearest mismatch.

**Complexity estimate:** Major — tuner control depth spans runtime behavior, hardware-specific options, and API contract coverage. Typical effort is 2-4 sprints depending on backend parity.

On desktop, the tuner area is not just a status board. It is an active control surface with selection, configuration, and hardware-specific adjustments. In the web app, the current tuner page behaves mostly like a read-only card grid.

Why this feels wrong:

- Tuners are a first-class operational object in sdrtrunk.
- The web already exposes tuner-related capabilities in the platform plan, and the client API already exposes at least enable/disable and retune endpoints.
- The current page does not expose the control depth users expect when they click `Tuners`.

What the web should do instead:

- Add a tuner detail/editor route or expandable inline editor. *(Tier: Major — requires operational editing flow, state handling, and likely backend contract expansion.)*
- Expose enable/disable, retune, and supported tuner-specific controls. *(Tier: Major — involves validating hardware-specific command paths and error handling.)*
- Link each tuner clearly to its spectrum view. *(Tier: Moderate — mostly route and navigation integration with modest backend touchpoints.)*
- Treat tuner status, control, and spectrum as one connected workflow rather than three loosely related surfaces. *(Tier: Major — requires coordinated UX/state model across multiple existing pages.)*

### 2. Broadcasts Are Under-Modeled (Moderate)

The broadcasts page currently behaves like a generic network target editor. That is too thin compared to both the desktop Streaming Editor and the web platform plan.

**Complexity estimate:** Moderate — mostly frontend conditional form logic using existing DTO fields, with moderate validation and UX work.

Why this feels wrong:

- The broadcast DTO already includes type-specific fields such as API keys, mount points, genre, bitrate, feed/system/stream identifiers, and related metadata.
- The current form only exposes a shallow common subset.
- Different broadcast targets have materially different configuration needs, so a single generic form obscures what the feature actually does.

What the web should do instead:

- Render conditional fields based on broadcast type. *(Tier: Moderate — primarily frontend dynamic form rendering tied to existing type-specific DTO fields.)*
- Keep alias-list assignment integrated with the main editing flow. *(Tier: Moderate — cross-form UX coordination and validation consistency work.)*
- Make the page feel like a real streaming/broadcast configuration tool, not just a socket destination form. *(Tier: Moderate — mostly UX restructuring and field grouping.)*

### 3. Aliases Read Like A Report, Not An Editor (Major)

The current aliases page is useful for browsing, but it does not yet feel like a real replacement for the desktop alias editor family.

**Complexity estimate:** Major — alias CRUD, identifier editing, and action workflows require deeper authoring UX plus backend request-shape maturity.

Why this feels wrong:

- On desktop, alias management is a major authoring workflow, not just a table view.
- The current web surface is mostly read-oriented.
- There is no obvious web-side editing flow for the thing operators will eventually need most: creating and maintaining identifiers and alias metadata.

Important nuance:

- This looks like both a frontend gap and a broader platform-depth gap. The current generated client request shape is still very thin, so the web UI is not the only missing piece here.

What the web should do instead:

- Add clear alias CRUD flows. *(Tier: Major — core metadata authoring surface with high migration impact and broader API coupling.)*
- Support identifier editing as a first-class workflow. *(Tier: Major — complex editor state and polymorphic identifier form support.)*
- Eventually support the richer alias actions that matter on the desktop side. *(Tier: Major — action-type UX plus backend mutation coverage expansion.)*
- Consider a list-plus-detail editor pattern instead of a browse-only table. *(Tier: Moderate — frontend information architecture shift with minimal protocol risk.)*

### 4. Icon Manager Is Missing The "Manage" Part (Moderate)

The current icon page can list icons, set a default, and delete. That is not enough for something labeled `Icon Manager`.

**Complexity estimate:** Moderate — mostly frontend asset-management flows and API wiring; standard upload/preview mechanics with low domain risk.

Why this feels wrong:

- Management implies create/upload/replace/preview, not only destructive and default-setting actions.
- The desktop concept is asset management, not only asset cleanup.

What the web should do instead:

- Add upload/import. *(Tier: Moderate — mostly frontend file handling with straightforward API integration; estimate: 1 sprint.)*
- Add preview. *(Tier: Moderate — mostly frontend rendering/cache behavior using existing image endpoints.)*
- Keep set-default and delete, but make them secondary to basic asset creation and selection. *(Tier: Quick Win — control hierarchy and layout emphasis change.)*

### 5. Navigation Is Flatter Than The Desktop Mental Model (Quick Win)

The current sidebar gives nearly every domain the same visual weight. That works mechanically, but it weakens the distinction between runtime monitoring surfaces and configuration/library surfaces.

This is not as serious as the tuner or alias gaps, but it is still a UX mismatch.

What the web should do instead:

- Group navigation into sections such as `Monitoring`, `Configuration`, `Assets`, `Integrations`, and `System`. *(Tier: Quick Win — taxonomy and menu-structure update.)*
- Keep the browser-friendly sidebar, but preserve the desktop notion that some surfaces are runtime/operational and others are editor/admin tools. *(Tier: Quick Win — UX labeling/grouping alignment.)*

**Complexity estimate:** Quick Win — mostly information architecture and layout grouping with minimal backend dependency.

### 6. Channel Editing Is Mostly Good, But Channel Creation Is Too Minimal (Quick Win)

Channels are not a full mismatch. The channel detail page already does much better than the tuner, alias, or icon pages and is one of the stronger desktop-to-web translations.

The remaining issue is workflow shape:

- The create form on the channel list page is very shallow.
- The deeper channel editor lives on the detail page.
- That split is workable, but the current flow stops short of guiding the user from minimal creation into full configuration.

Recommended adjustment:

- After creating a channel, redirect directly into the channel detail/editor route. *(Tier: Quick Win — route handoff polish with minimal backend dependency; estimate: <1 sprint.)*
- Treat the list-page form as a seed step, not the full authoring experience. *(Tier: Quick Win — minor workflow framing and onboarding copy/UX updates.)*

## Current Parity Assessment

**Assessment Key**

- Good divergence = Web-native pattern improves on desktop model.
- Good translation = Desktop workflow preserved with web-appropriate presentation.
- Weak / out of place = Missing operational depth from desktop counterpart.

| Area | Current Web Translation | Assessment |
|---|---|---|
| Dashboard | Web-native summary surface | Good divergence |
| Monitoring / Now Playing | Preserves live runtime focus | Good translation |
| Channel detail | Real detail + edit workflow | Good translation |
| Settings | Route-based sections | Good divergence |
| Map | Dedicated page | Good translation |
| Spectrum | Dedicated page | Good translation |
| Tuners | Mostly passive overview | Weak / out of place |
| Broadcasts | Too generic for feature depth | Weak / out of place |
| Aliases | Browse-heavy, edit-light | Weak / out of place |
| Icons | Missing creation/upload/edit affordances | Weak / out of place |
| Navigation hierarchy | Functional but too flat | Needs refinement |

## Recommended Target Shape For The Web

If the goal is to feel like `sdrtrunk on the web`, the web should mirror the desktop **conceptually** like this:

### Monitoring

- Dashboard
- Monitoring
- Tuners
- Spectrum
- Map

These are the live operational surfaces.

### Configuration

- Channels
- Aliases
- Channel Maps
- Broadcasts

These should be real editors, not just inventories.

### Assets / Library

- Playlists
- Icons
- Recordings

These are supporting resources and long-lived data.

### Integrations And System

- RadioReference
- Settings
- Diagnostics

These are system/admin workflows rather than runtime operations.

### Implementation Note

- Represent the groups `Monitoring`, `Configuration`, `Assets / Library`, and `Integrations And System` as sidebar section headers.
- Route prefixes are recommended for clarity (for example `/monitoring/*`, `/config/*`, `/assets/*`, `/system/*`), but keep the exact structure optional.
- Preserve deep links regardless of grouping so direct URLs into any page continue to work.

## Recommendation

Do **not** try to make the web frontend mirror the desktop almost exactly.

Instead:

1. Mirror the desktop's **information architecture and operator intent**.
2. Keep web-native route/page workflows.
3. Fix the places where a desktop editor became a passive report or an over-generic form.

If I had to prioritize the current mismatches, I would do them in this order:

**Prioritization basis:** ordered by operational frequency, migration impact, and depth currently hidden by shallow web flows.

1. Tuner control depth — most frequent operator touchpoint; read-only tuner workflows block core runtime operation.
2. Alias editing depth — central metadata authoring workflow; weak editing coverage blocks practical desktop migration.
3. Broadcast type-specific configuration — capability exists in DTO-backed model but remains hidden behind a shallow generic form.
4. Icon upload/create management — important asset workflow with lower operator frequency than tuner/alias editing.
5. Navigation grouping and post-create channel flow — UX polish with current functional workarounds already available.

## Web Change Map

If the goal is to satisfy the recommendations above, these are the main web surfaces that need to change.

| Recommendation Area | Primary Web Surface | What Needs To Change |
|---|---|---|
| Navigation hierarchy | `web/src/components/AppShell.tsx`, `web/src/App.tsx` | Group routes and sidebar entries by operator intent: monitoring, configuration, assets, integrations, system. The current flat nav works, but it hides the desktop workflow hierarchy. |
| Tuner control depth | `web/src/pages/TunerList.tsx`, `web/src/pages/SpectrumView.tsx`, `web/src/api/client.ts` | Turn tuners from a passive card grid into a control workflow. Add drill-down or inline editing, expose enable/disable and retune directly, link tuners more explicitly to spectrum, and expand the client contract when fuller tuner configuration is available. |
| Channel creation flow | `web/src/pages/ChannelList.tsx`, `web/src/pages/ChannelDetail.tsx` | Keep lightweight creation if desired, but redirect into the full channel editor immediately after create so the real authoring flow lives in the detail route rather than stopping at a shallow seed form. |
| Broadcast configuration depth | `web/src/pages/Broadcasts.tsx`, `web/src/api/client.ts` | Replace the generic host/port form with type-aware editing that reveals the fields already implied by the DTO and platform plan. Alias-list assignment should feel integrated with the main editor, not bolted on as a side action. |
| Alias authoring | `web/src/pages/AliasList.tsx`, `web/src/api/client.ts` | Move from browse-only presentation to real CRUD and identifier editing. This likely needs both a richer page flow and a richer API contract than the current thin request shape. |
| Icon management | `web/src/pages/IconManager.tsx`, `web/src/api/client.ts` | Add upload/import, preview, and replacement flows. The current page covers default-selection and deletion, but not the asset creation side implied by the word manager. |

The rest of the current web app is mostly in refinement territory rather than structural rework.

- `web/src/pages/Dashboard.tsx`: keep as a web-native overview.
- `web/src/pages/NowPlaying.tsx`: keep as a primary runtime monitoring surface.
- `web/src/pages/Settings.tsx`: keep the route-based section model.
- `web/src/pages/MapView.tsx`: keep as a dedicated full-page operational view.
- `web/src/pages/SpectrumView.tsx`: keep as a dedicated full-page operational view, but connect it more tightly to tuner control.

## Scope Note

This review focused most heavily on the desktop shell and the current web surfaces for dashboard, monitoring, channels, tuners, spectrum, map, settings, aliases, broadcasts, and icons. Playlists, recordings, diagnostics, and integrations were sanity-checked at the route/platform level but not audited to the same depth as the areas above.