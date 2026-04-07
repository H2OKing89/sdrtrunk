# Issues Backlog

Note: Verify and apply fixes only where needed. Line-number references were intentionally removed; use file paths, symbols, and the fix text below to locate each finding in current code.

## Table Of Contents
- [Issues File Maintenance](#issues-file-maintenance)
- [Config And Docs](#config-and-docs)
- [Backend](#backend)
- [Frontend](#frontend)
- [Tests](#tests)
- [E2E And Tooling](#e2e-and-tooling)

## Issues File Maintenance

- [x] DOC-001 issues.md
  Problem: The file contains a repeated boilerplate line "Verify each finding against the current code and only fix it if needed." scattered across many items which bloats and reduces readability.
  Fix: edit issues.md to remove all repeated occurrences and instead add a single consolidated note near the top (e.g., after the first line) such as "Note: Verify and apply fixes only where needed." and ensure every issue block retains its unique description text unchanged; search for the exact repeated phrase to delete duplicates and add the single header note so the file content and issue identifiers remain intact.
  Refs: issues.md

- [x] DOC-002 issues.md
  Problem: Summarize and rewrite overly long review descriptions into the suggested concise template (In @<file> at line <N>: **Problem:** <1 sentence> **Fix:** <1-2 sentences> **Refs:** <symbols/methods>) for each finding whose content exceeds ~100–200 words (examples include the Alias/mUuid entry referencing Alias#mUuid and getUuid(), ChannelMap.setUuid/getUuid, PlaylistManager.saveNow/mPlaylistSavePending, etc.), keeping the same technical guidance but stripping explanatory prose and long rationale.
  Fix: for each entry replace the multi-paragraph text with a single short Problem/Fix/Refs block referencing the unique symbols (class names, methods, fields like Alias#mUuid, ChannelMap#setUuid, PlaylistManager#saveNow, WebServerPreference#setJwtSecretBase64, CorsOriginParser.parseAllowedOrigins, FxThreadHelper.isFxToolkitInitialized, WebSocketConfiguration.stompHeartbeatScheduler, WebEventBridgeService.attachProcessingChainListener, WebLogBuffer.snapshot, WebSpectralService.getTuner/mGroups, and others) so maintainers can locate and apply fixes quickly while preserving all actionable steps.
  Refs: issues.md

- [x] DOC-003 issues.md
  Problem: The issues.md file is a single flat list making navigation and triage hard.
  Fix: reorganize it by adding a Table of Contents and grouped sections (e.g., Backend Critical, Backend Refactor, Frontend, Tests, Config) with Markdown anchors and headings, or split into component files (issues-backend.md, issues-frontend.md, issues-tests.md) and update the top-level index to link to them; ensure each reported item retains its original text but is moved under the appropriate heading and that the TOC entries use correct anchor names (matching headings) so links navigate properly, and run a quick link-check to confirm anchors resolve.
  Refs: issues.md

- [x] DOC-004 issues.md
  Problem: The issues.md page is an unstructured backlog that should be converted into trackable, triageable items.
  Fix: migrate its entries into your chosen issue-tracking mechanism (prefer GitHub Issues): create per-finding issues (use clear titles like "Alias.java: mUuid thread-safety"), add labels (backend/frontend/critical/refactor), assignee and status, and reference the original issues.md entry in each issue for context; alternatively, if you prefer an interim in-repo representation, replace the long prose with a structured markdown checklist (one line per issue referencing the file and symbol, e.g., "Backend: Alias.java - mUuid thread-safety") and/or add inline TODO comments (e.g., // TODO(issue-XYZ): Fix mUuid race in Alias.java) at the exact code locations so IDEs/linters can find them; ensure every original item is represented, record the chosen tracking IDs back into issues.md (or close/replace it) so nothing is lost and CI/tooling can surface progress.
  Refs: issues.md

- [x] DOC-005 issues.md
  Problem: The review notes that many findings rely on fragile line-number references which will go stale.
  Fix: update each comment to remove hard line numbers and instead (1) reference unique symbols (e.g., class/method/field names like Alias.mUuid, ChannelMap.getUuid/setUuid, PlaylistManager.saveNow/mPlaylistSavePending, WebServerManager ownerRead/ownerWrite/noExecute, etc.) so the target is findable after edits, (2) include a 1–3 line code snippet or short signature (not full file) showing the impacted declaration when helpful (e.g., "private String mUuid;" or "public void setUuid(String uuid)"), and (3) keep the existing "Verify each finding against the current code" instruction so implementers must confirm before changing; apply this pattern across the PR comments to make fixes robust to refactors.
  Refs: issues.md


## Config And Docs

- [x] CFG-001 .gitignore
  Problem: The .gitignore has inconsistent anchoring (e.g., `data/`, `logs/`, `web/*` vs `/manage.sh`, `/bin/`).
  Fix: update the patterns that should match only at repo root to use a leading slash (change `data/` -> `/data/`, `logs/` -> `/logs/`, `web/*` -> `/web/*`, etc.), and apply the same root-anchoring consistency to the other related entries noted (lines referenced around 33-39) so all root-only paths use a leading `/`.
  Refs: .gitignore

- [x] CFG-002 .vscode/settings.json
  Problem: The VM argument string containing the experimental module jdk.incubator.vector should be documented and monitored: add a note in your project docs (e.g., README/TESTING) calling out the dependency on the incubator API (jdk.incubator.vector) and the risk of breakage across Java upgrades, and update any CI/test runbooks to check Java compatibility.
  Fix: also simplify the vmArgs by consolidating multiple --add-modules entries into a single --add-modules flag (e.g., combine jdk.incubator.vector and java.naming) so the string using vmArgs and the --add-modules token is clearer and easier to maintain.
  Refs: .vscode/settings.json

- [x] CFG-003 scripts/validate_doc_paths.py
  Problem: The error message is hardcoded to "DESKTOP_GUI_DISSECTION.md" instead of using the actual doc path.
  Fix: update the print statements in the missing-block to reference the doc_file variable (used earlier) so messages reflect the provided CLI argument, e.g., replace the literal filename in the first print and any subsequent message text with doc_file and keep the rest of the formatting (len(missing), listing each p, and the final guidance) unchanged; locate this logic around the missing handling in validate_doc_paths.py where the missing list is printed.
  Refs: scripts/validate_doc_paths.py

- [x] CFG-004 web/specs/openapi.json
  Problem: The OpenAPI schema MapViewSettingsDTO and the service validation disagree on allowed zoom values.
  Fix: change the MapViewSettingsDTO "zoom" property to match the service by setting "minimum" to 1 and "maximum" to 16 so it aligns with the MapEntityService constants MIN_ZOOM and MAX_ZOOM and prevents clients from sending values the service will reject.
  Refs: web/specs/openapi.json


## Backend

- [x] BE-001 src/main/java/io/github/dsheirer/audio/broadcast/BroadcastConfiguration.java
  Problem: getUuid() currently lazily generates and assigns mUuid and logs via mLog on first access, which mutates state in a getter and can race under concurrent calls.
  Fix: to fix, make the lazy initialization thread-safe by either synchronizing the initialization path in getUuid() (e.g., double-checked locking around mUuid) or replace mUuid with an AtomicReference<String> and use compareAndSet to install the generated UUID and log once; reference the getUuid method, the mUuid field, and mLog logger when applying the change.
  Refs: src/main/java/io/github/dsheirer/audio/broadcast/BroadcastConfiguration.java

- [x] BE-002 src/main/java/io/github/dsheirer/controller/channel/map/ChannelMap.java
  Problem: Make access to mUuid consistent by adding synchronized to both hasUuid() and setUuid(String) so they match getUuid().
  Fix: update the method signatures for hasUuid() and setUuid(String uuid) to be synchronized and keep existing logic (hasUuid returns mUuid != null && !mUuid.isBlank(); setUuid assigns mUuid = UuidValidationUtils.validateAndSetUuid(uuid, mUuid, mLog, "ChannelMap")).
  Refs: src/main/java/io/github/dsheirer/controller/channel/map/ChannelMap.java

- [x] BE-003 src/main/java/io/github/dsheirer/gui/SDRTrunk.java
  Problem: mJavaFxWindowManager.shutdown() can NPE in headless mode.
  Fix: modify the shutdown sequence to null-check mJavaFxWindowManager before calling shutdown (similar to the existing guards for other managers), e.g., only call mJavaFxWindowManager.shutdown() if mJavaFxWindowManager != null so headless runs don't crash during shutdown.
  Refs: src/main/java/io/github/dsheirer/gui/SDRTrunk.java

- [x] BE-004 src/main/java/io/github/dsheirer/preference/web/WebServerPreference.java
  Problem: The getPort() method currently parses Integer from the system property "sdrtrunk.web.port" but does not validate the port range.
  Fix: after parsing the integer in getPort() validate it matches the same bounds used by setPort() (0-65535), and if out of range log a warning (using LOGGER.warn with the parsed value) and fall back to the stored preference rather than returning the invalid value; ensure NumberFormatException handling remains for non-numeric values and that valid in-range values are still returned.
  Refs: src/main/java/io/github/dsheirer/preference/web/WebServerPreference.java

- [x] BE-005 src/main/java/io/github/dsheirer/preference/web/WebServerPreference.java
  Problem: The setter setJwtSecretBase64 currently only checks for blank input.
  Fix: change it to validate that the provided string is valid Base64 and decodes to at least 32 bytes (256 bits) before persisting to PREF_JWT_SECRET_BASE64. Use a Base64 decoder to attempt decoding the trimmed value, catch any decoding exceptions and throw IllegalArgumentException with a clear message if decoding fails, and throw IllegalArgumentException if the decoded byte[] length < 32; only call mPreferences.put(...) and notifyPreferenceUpdated() after these checks pass.
  Refs: src/main/java/io/github/dsheirer/preference/web/WebServerPreference.java

- [x] BE-006 src/main/java/io/github/dsheirer/web/WebSocketConfiguration.java
  Problem: In the stompHeartbeatScheduler() @Bean method remove the explicit scheduler.initialize() call because ThreadPoolTaskScheduler implements InitializingBean and Spring will call afterPropertiesSet()/initialize() for you.
  Fix: update the method (in WebSocketConfiguration class, stompHeartbeatScheduler) to set pool size, thread name prefix, wait-for-tasks and await-termination but do not invoke initialize() manually.
  Refs: src/main/java/io/github/dsheirer/web/WebSocketConfiguration.java

- [x] BE-007 src/main/java/io/github/dsheirer/web/bridge/WebAudioService.java
  Problem: drainQueuedSegments has an overly complex outer loop.
  Fix: simplify by replacing the outer while(remainingIterations-- > 0) pattern with a single bounded loop that repeatedly drains pollIncoming() and mPending until both are empty or MAX_DRAIN_ITERATIONS is reached, then perform the same forced-clear fallback; specifically, in drainQueuedSegments use a for loop (or while with an explicit iteration counter) that on each iteration fully drains pollIncoming() (via pollIncoming() loop) and clears mPending (decrementing consumer counts), break early if isIncomingEmpty() && mPending.isEmpty(), and if the loop exits due to reaching MAX_DRAIN_ITERATIONS keep the existing warning and forced-clear logic; reference symbols: drainQueuedSegments, pollIncoming(), mPending, isIncomingEmpty(), MAX_DRAIN_ITERATIONS, shutdownNow().
  Refs: src/main/java/io/github/dsheirer/web/bridge/WebAudioService.java

- [x] BE-008 src/main/java/io/github/dsheirer/web/bridge/WebAudioService.java
  Problem: The StreamConsumer inner class unnecessarily uses fully-qualified java.util.concurrent.LinkedBlockingQueue.
  Fix: add "import java.util.concurrent.LinkedBlockingQueue" at the top of the file and replace occurrences of "java.util.concurrent.LinkedBlockingQueue<byte[]>" with the simple "LinkedBlockingQueue<byte[]>" for the mQueue field and its getter (refer to StreamConsumer, mQueue, getQueue()) to improve consistency and readability.
  Refs: src/main/java/io/github/dsheirer/web/bridge/WebAudioService.java

- [x] BE-009 src/main/java/io/github/dsheirer/web/bridge/WebAudioService.java
  Problem: The receiveFromChannel method currently uses mConsumers.stream().anyMatch(...) for each incoming AudioSegment which allocates a Stream and adds overhead.
  Fix: replace that stream call with an explicit for-loop iterating mConsumers (early-exiting when a matching consumer is found) to check !c.isClosed() and (c.getChannelUuid() == null || c.getChannelUuid().equals(channelUuid)); keep the existing behavior of calling segment.decrementConsumerCount() and returning when no consumer is found, and otherwise call enqueueIncoming(new PendingAudioSegment(channelUuid, segment)).
  Refs: src/main/java/io/github/dsheirer/web/bridge/WebAudioService.java

- [x] BE-010 src/main/java/io/github/dsheirer/web/bridge/WebEventBridgeService.java
  Problem: Current code synchronizes on mPendingEvents which mixes external locking with LinkedBlockingDeque's internal locks and can still race.
  Fix: replace synchronized(mPendingEvents) with synchronized(mSyncLock) so the poll-then-offer sequence (the calls to mPendingEvents.offer, mPendingEvents.poll, the dropped flags droppedOldest/droppedNewest, mDroppedEventCount.incrementAndGet, and queueSize = mPendingEvents.size()) is done under the dedicated lock mSyncLock to provide the intended atomicity for PendingDecodeEvent handling.
  Refs: src/main/java/io/github/dsheirer/web/bridge/WebEventBridgeService.java

- [x] BE-011 src/main/java/io/github/dsheirer/web/bridge/WebEventBridgeService.java
  Problem: The field mKnownRecordingFiles (and mRecordingSnapshotInitialized) in WebEventBridgeService are accessed from the scheduler thread and from start(), causing visibility/race issues.
  Fix: update the field declarations to be volatile (e.g., declare volatile Set<String> mKnownRecordingFiles and volatile boolean mRecordingSnapshotInitialized) or ensure all accesses are inside the existing synchronization (mSyncLock) so updates from the scheduler are visible to the main thread; locate the fields in WebEventBridgeService and adjust their declarations or wrap reads/writes in synchronized(mSyncLock) blocks consistently.
  Refs: src/main/java/io/github/dsheirer/web/bridge/WebEventBridgeService.java

- [x] BE-012 src/main/java/io/github/dsheirer/web/bridge/WebLogBuffer.java
  Problem: The getLines method currently builds and scans the entire snapshot even when no filter is provided.
  Fix: update getLines(String filter) flow so that if lowerFilter is null you avoid the loop and directly take the tail slice: compute start = Math.max(0, snapshot.size() - maxCount) and add snapshot.subList(start, snapshot.size()) (or copy those elements into result) then return, otherwise keep the existing filtered reverse-then-reverse logic; refer to getLines, lowerFilter, snapshot and maxCount when making the change.
  Refs: src/main/java/io/github/dsheirer/web/bridge/WebLogBuffer.java

- [x] BE-013 src/main/java/io/github/dsheirer/web/bridge/WebSignalBridgeService.java
  Problem: The NOTIFICATION_SQUELCH_AUTO_TRACK case uses two separate synchronized(state) blocks for the autoTrackValue == 1 and == 0 branches.
  Fix: consolidate them by using a single synchronized(state) block (around the assignments to state.mSquelchAutoTrack and state.mDirty) and set state.mSquelchAutoTrack to (autoTrackValue == 1) inside it, preserving the existing null check, logging, and the unexpected-value branch; refer to the NOTIFICATION_SQUELCH_AUTO_TRACK case handling in WebSignalBridgeService.java and the state fields mSquelchAutoTrack and mDirty when making the change.
  Refs: src/main/java/io/github/dsheirer/web/bridge/WebSignalBridgeService.java

- [x] BE-014 src/main/java/io/github/dsheirer/web/controller/AliasController.java
  Problem: deleteAliasList currently returns ResponseEntity.notFound().build() when mAliasService.deleteAliasList(name) is false, while deleteAlias throws NoSuchElementException for missing resources.
  Fix: make deleteAliasList consistent by throwing NoSuchElementException (e.g., throw new NoSuchElementException("Alias list not found: " + name)) instead of returning ResponseEntity.notFound(), so the same exception-based 404 handling used by deleteAlias and update methods is applied; reference the deleteAliasList method and mAliasService.deleteAliasList call when making the change.
  Refs: src/main/java/io/github/dsheirer/web/controller/AliasController.java

- [x] BE-015 src/main/java/io/github/dsheirer/web/controller/AudioController.java
  Problem: The AudioController constructor should perform fail-fast null checks like other controllers: wrap each constructor parameter (AudioService audioService, WebAudioService webAudioService, MutationRateLimiter mutationRateLimiter) with Objects.requireNonNull and assign the results to the fields (mAudioService, mWebAudioService, mMutationRateLimiter) so a null dependency throws immediately in the AudioController(AudioService, WebAudioService, MutationRateLimiter) constructor instead of later causing an NPE.
  Fix: Verify the current implementation and apply the requested change if the finding is still valid.
  Refs: src/main/java/io/github/dsheirer/web/controller/AudioController.java

- [x] BE-016 src/main/java/io/github/dsheirer/web/controller/BroadcastController.java
  Problem: The controller call may pass a null list to the service if SetAliasListsRequest.getAliasListNames() is null.
  Fix: update setAliasLists to guard against null by passing an empty list instead (e.g., replace the direct request.getAliasListNames() usage with a null-safe fallback such as Optional.ofNullable(request.getAliasListNames()).orElse(Collections.emptyList())) or alternatively enforce non-null on the DTO (add @NotNull on the aliasListNames getter/field in SetAliasListsRequest) so that mBroadcastService.setAliasListsForBroadcast(id, ...) never receives null.
  Refs: src/main/java/io/github/dsheirer/web/controller/BroadcastController.java

- [x] BE-017 src/main/java/io/github/dsheirer/web/controller/CalibrationController.java
  Problem: The updateCalibrationPreferences method returns a bare 400 when no preference fields are set (changeRequested false).
  Fix: update it to return a structured error body or throw an application exception that GlobalExceptionHandler maps to a JSON error so clients get a clear message. Modify updateCalibrationPreferences (and/or PreferencesRequest validation) to include a descriptive error payload (e.g., "At least one preference must be provided") when responding badRequest(), or throw a custom BadRequestException that GlobalExceptionHandler will translate into the structured error response; keep rate-limiting via mMutationRateLimiter and the final call to mCalibrationService.updatePreferences unchanged.
  Refs: src/main/java/io/github/dsheirer/web/controller/CalibrationController.java

- [x] BE-018 src/main/java/io/github/dsheirer/web/controller/ChannelController.java
  Problem: handleChannelOperation currently catches ChannelException but lets NoSuchElementException (thrown on missing channel) propagate to be handled elsewhere.
  Fix: add a brief inline comment above the NoSuchElementException throw (or above the method) clarifying that NoSuchElementException is intentionally not caught here because GlobalExceptionHandler handles it and maps it to a 404, while ChannelException is translated to a 409; reference the method name handleChannelOperation and the exception types ChannelException and NoSuchElementException so future maintainers understand the asymmetry.
  Refs: src/main/java/io/github/dsheirer/web/controller/ChannelController.java

- [x] BE-019 src/main/java/io/github/dsheirer/web/controller/ChannelController.java
  Problem: Update getDecodeEventHistory and getMessageHistory to first verify the channel exists via mChannelService (e.g. by calling an existence-check or fetch method on mChannelService) and if not present throw NoSuchElementException so callers receive a 404-consistent response.
  Fix: then return the event/message history only after existence is confirmed. Use the existing mChannelService methods to perform the check before calling getDecodeEventHistory/getMessageHistory to keep behavior consistent with other endpoints.
  Refs: src/main/java/io/github/dsheirer/web/controller/ChannelController.java

- [x] BE-020 src/main/java/io/github/dsheirer/web/controller/EventController.java
  Problem: EventController currently throws IllegalArgumentException for a negative since but silently normalizes a negative offset to 0 (via effectiveOffset), causing inconsistent validation.
  Fix: make behavior consistent by validating offset the same way as since: add a check (e.g., if(offset < 0) throw new IllegalArgumentException("offset must be non-negative")) alongside the existing since check and remove/keep the Math.max normalization as appropriate, update effectiveOffset usage (and any related constants like MAX_LIMIT/effectiveLimit) accordingly, and add a unit test that asserts a negative offset produces the expected IllegalArgumentException to cover the new contract.
  Refs: src/main/java/io/github/dsheirer/web/controller/EventController.java

- [x] BE-021 src/main/java/io/github/dsheirer/web/controller/PlaylistController.java
  Problem: Constructor PlaylistController currently assigns dependencies without null checks.
  Fix: update the PlaylistController(PlaylistService playlistService, MutationRateLimiter mutationRateLimiter) constructor to validate inputs by calling Objects.requireNonNull(playlistService, "playlistService") and Objects.requireNonNull(mutationRateLimiter, "mutationRateLimiter") before assigning to mPlaylistService and mMutationRateLimiter, and add an import for java.util.Objects if not present.
  Refs: src/main/java/io/github/dsheirer/web/controller/PlaylistController.java

- [x] BE-022 src/main/java/io/github/dsheirer/web/controller/RecordingController.java
  Problem: The downloadRecording method has a TOCTOU race between Files.size(path) and Files.copy(path, out) causing incorrect Content-Length or mid-stream failures if the file changes.
  Fix: to fix either: 1) remove setting Content-Length (do not call headers.setContentLength) so the response is streamed without a fixed length, or 2) open the file once and stream from that fixed handle (e.g., obtain an InputStream/ReadableByteChannel from Files.newInputStream(path) or FileChannel, determine its size via the opened channel and copy from that stream) and use that single handle in the StreamingResponseBody; update code references: downloadRecording, Files.size, Files.copy, StreamingResponseBody, and headers.setContentLength accordingly.
  Refs: src/main/java/io/github/dsheirer/web/controller/RecordingController.java

- [x] BE-023 src/main/java/io/github/dsheirer/web/controller/SpectrumController.java
  Problem: The current SpectrumController code catches broad RuntimeException for calls to tuner.getTunerController().getFrequency() and getSampleRate(), which can mask unrelated bugs.
  Fix: update the try/catch blocks to either perform explicit null checks on tuner and tuner.getTunerController() before calling getFrequency() and getSampleRate(), and/or catch only the specific exceptions those methods declare (e.g., a TunerException or IllegalStateException if applicable) instead of RuntimeException, and keep the LOGGER.warn(...) calls for the specific caught exception to include e.getMessage().
  Refs: src/main/java/io/github/dsheirer/web/controller/SpectrumController.java

- [x] BE-024 src/main/java/io/github/dsheirer/web/dto/AliasActionDTO.java
  Problem: The isValidForType() validator in AliasActionDTO currently accepts unknown type strings.
  Fix: update AliasActionDTO.isValidForType() to normalize type and attempt to parse it against the AliasActionType enum (e.g., AliasActionType.valueOf(normalizedType)) and return false if parsing fails, while keeping the existing checks for CLIP and SCRIPT to validate path/script presence; ensure the method returns false for unrecognized types so invalid values cause validation failure and a 400 response.
  Refs: src/main/java/io/github/dsheirer/web/dto/AliasActionDTO.java

- [x] BE-025 src/main/java/io/github/dsheirer/web/dto/ChannelDTO.java
  Problem: The constructor in ChannelDTO currently does a shallow copy for decoderConfig (this.decoderConfig = decoderConfig != null ? Collections.unmodifiableMap(new LinkedHashMap<>(decoderConfig)) : null), which leaves nested mutable values exposed.
  Fix: update ChannelDTO's constructor (and the decoderConfig field handling) to deep-copy nested Maps/Lists (e.g., recursively copy Map and List values into new immutable equivalents) before wrapping with Collections.unmodifiableMap, or alternatively add a clear Javadoc on ChannelDTO/decoderConfig stating callers must not mutate nested values and add a unit test that constructs a map with a nested List, mutates the original List after building ChannelDTO, and asserts the DTO's decoderConfig remains unchanged.
  Refs: src/main/java/io/github/dsheirer/web/dto/ChannelDTO.java

- [x] BE-026 src/main/java/io/github/dsheirer/web/dto/ChannelRequestDTO.java
  Problem: The getters expose mutable internal collections.
  Fix: change getDecoderConfig(), getAuxiliaryDecoders(), getRecordingTypes(), and getEventLogTypes() to return either unmodifiable views (e.g., Collections.unmodifiableMap / Collections.unmodifiableList) or defensive copies of the internal fields instead of returning the fields directly, leaving the setters' null-to-empty initialization as-is; update any callers/tests if they rely on mutating the returned collections and add a unit test that verifies the returned collections cannot be modified (or that modifying them does not alter the DTO's internal state).
  Refs: src/main/java/io/github/dsheirer/web/dto/ChannelRequestDTO.java

- [x] BE-027 src/main/java/io/github/dsheirer/web/dto/RadioReferenceImportRequestDTO.java
  Problem: Add an import for java.util.Objects and use Objects::nonNull in the stream filters to make the code consistent.
  Fix: update the two methods setSiteIds(List<Integer> siteIds) and setTalkgroupIds(List<Integer> talkgroupIds) to replace java.util.Objects::nonNull with Objects::nonNull after adding the import.
  Refs: src/main/java/io/github/dsheirer/web/dto/RadioReferenceImportRequestDTO.java

- [x] BE-028 src/main/java/io/github/dsheirer/web/dto/RadioReferenceLoginRequestDTO.java
  Problem: The annotations on the mPassword field in RadioReferenceLoginRequestDTO are indented inconsistently.
  Fix: remove the extra leading whitespace so the @NotBlank, @Schema and @JsonProperty annotations align with the other field annotations in the class (i.e., left-align them with the surrounding annotation style) to improve readability and avoid merge conflicts.
  Refs: src/main/java/io/github/dsheirer/web/dto/RadioReferenceLoginRequestDTO.java

- [x] BE-029 src/main/java/io/github/dsheirer/web/dto/RadioReferenceSiteFrequencyDTO.java
  Problem: The RadioReferenceSiteFrequencyDTO record currently allows channelId to be null.
  Fix: add a compact constructor in RadioReferenceSiteFrequencyDTO that calls Objects.requireNonNull(channelId, "channelId") to enforce non-nullity (or alternatively document nullability), referencing the record name RadioReferenceSiteFrequencyDTO and the channelId component so this DTO matches other DTOs like AudioDeviceDTO in null validation.
  Refs: src/main/java/io/github/dsheirer/web/dto/RadioReferenceSiteFrequencyDTO.java

- [x] BE-030 src/main/java/io/github/dsheirer/web/dto/SetAliasListsRequest.java
  Problem: The field-level @NotNull on mAliasListNames is bypassed because setAliasListNames currently converts a null input into an empty list.
  Fix: update setAliasListNames so it does not coerce null to an empty list — preserve nulls so the validation on mAliasListNames can fire, but continue to defensively copy non-null inputs into a new ArrayList; keep getAliasListNames returning an unmodifiable view. Target the setAliasListNames method and mAliasListNames field when making this change.
  Refs: src/main/java/io/github/dsheirer/web/dto/SetAliasListsRequest.java

- [x] BE-031 src/main/java/io/github/dsheirer/web/dto/SystemInfoDTO.java
  Problem: The SystemInfoDTO record's canonical constructor validates its String fields but does not check that startTimeEpochMs is non-negative.
  Fix: add a validation in the SystemInfoDTO canonical constructor (the SystemInfoDTO(...) compact ctor) to verify startTimeEpochMs >= 0 and throw an IllegalArgumentException (with a clear message like "startTimeEpochMs must be >= 0") when violated, matching the approach used by RecordingDTO.lastModifiedMs for timestamp consistency.
  Refs: src/main/java/io/github/dsheirer/web/dto/SystemInfoDTO.java

- [x] BE-032 src/main/java/io/github/dsheirer/web/security/JwtAuthenticationFilter.java
  Problem: The field declaration VALIDATED_QUERY_CLAIMS_ATTRIBUTE in JwtAuthenticationFilter is indented inconsistently.
  Fix: fix it by aligning its leading whitespace with the other static field declarations in the class so the line "private static final String VALIDATED_QUERY_CLAIMS_ATTRIBUTE = JwtAuthenticationFilter.class.getName() + \".validatedQueryClaims\";" uses the same indentation level as surrounding fields.
  Refs: src/main/java/io/github/dsheirer/web/security/JwtAuthenticationFilter.java

- [x] BE-033 src/main/java/io/github/dsheirer/web/security/JwtService.java
  Problem: getClaims currently just calls validateToken, duplicating behavior.
  Fix: either remove getClaims or change it to avoid an extra parse by inlining validateToken's logic/return value. Edit the JwtService class: if you want a single preferred API, delete the getClaims(String token) method and update callers to use validateToken(String token), or replace getClaims's body with the actual validation/claim extraction logic from validateToken so getClaims is the direct, non-delegating accessor and update Javadoc to reflect the chosen behavior.
  Refs: src/main/java/io/github/dsheirer/web/security/JwtService.java

- [x] BE-034 src/main/java/io/github/dsheirer/web/service/AliasService.java
  Problem: The UUID and any property mutations must happen on the JavaFX thread: inside createAlias, construct the plain Alias with minimal safe data, then move alias.setUuid(...) and applyRequest(alias, req) into the FxThreadHelper.runAndWait block before calling mPlaylistManager.getAliasModel().addAlias(alias) (so all Alias property writes occur on the FX thread).
  Fix: keep toDTO(alias) after runAndWait and ensure no JavaFX-bound property is modified on the request thread.
  Refs: src/main/java/io/github/dsheirer/web/service/AliasService.java

- [x] BE-035 src/main/java/io/github/dsheirer/web/service/AliasService.java
  Problem: The loop in renameAliasList reassigns all Alias.aliasListName from oldName to newName via mPlaylistManager.getAliasModel().getAliases(), so calling mPlaylistManager.getAliasModel().deleteAliasList(oldName) afterwards is redundant and can be removed to avoid an unnecessary iteration.
  Fix: modify the renameAliasList implementation to drop the deleteAliasList(oldName) call and keep the explicit removal from mPlaylistManager.getAliasModel().aliasListNames(), or if you prefer to retain defensive behavior, keep deleteAliasList but add a clarifying comment above the call indicating it's intentional to guard against future changes.
  Refs: src/main/java/io/github/dsheirer/web/service/AliasService.java

- [x] BE-036 src/main/java/io/github/dsheirer/web/service/AliasService.java
  Problem: The color hex parsing in AliasService currently uses Long.parseLong(hex, 16) cast to int which relies on signed truncation for 8-digit ARGB values.
  Fix: replace this with Integer.parseUnsignedInt(hex, 16) (or explicitly document the truncation behavior) in the block that handles req.getColorHex() so ARGB values are parsed unambiguously as 32-bit unsigned hex and then assigned to alias.setColor(...), and update the NumberFormatException message/comment accordingly to clarify ARGB handling.
  Refs: src/main/java/io/github/dsheirer/web/service/AliasService.java

- [x] BE-037 src/main/java/io/github/dsheirer/web/service/AudioService.java
  Problem: getDescriptorId can produce duplicate IDs when Mixer.Info is null/blank.
  Fix: update getDescriptorId (and optionally sanitizeIdentityPart) to append a stable distinguishing token when mixer identity parts resolve to "unknown" (e.g., append a short hash of descriptor.toString() or System.identityHashCode(descriptor) or a provided index) so IDs become unique for devices with missing Mixer.Info; ensure the extra token is only added when mixerInfo is null/blank so existing IDs remain unchanged and adjust any callers that expect the ID format (e.g., setActiveDevice, isDescriptorActive) and add a unit test creating two AudioPlaybackDeviceDescriptor instances with null Mixer.Info but identical channels to verify uniqueness.
  Refs: src/main/java/io/github/dsheirer/web/service/AudioService.java

- [x] BE-038 src/main/java/io/github/dsheirer/web/service/BroadcastService.java
  Problem: The method migrateBroadcastChannelAssignments currently checks Platform.isFxApplicationThread() and conditionally calls FxThreadHelper.runAndWait, but all callers (e.g. updateBroadcastConfig) already execute inside an FX runAndWait.
  Fix: remove the redundant FX-thread check and the else branch and simply execute the migration body directly (or call migration.run()) to simplify the method, and add a short javadoc/comment on migrateBroadcastChannelAssignments stating that callers are expected to call it on the JavaFX application thread to preserve the intended thread-safety guarantee.
  Refs: src/main/java/io/github/dsheirer/web/service/BroadcastService.java

- [x] BE-039 src/main/java/io/github/dsheirer/web/service/BroadcastService.java
  Problem: The createBroadcastConfig method mutates the new BroadcastConfiguration (config.setUuid, setName, setHost, setPort, setEnabled, applyTypeSpecificUpdates) on the calling thread which may violate FX thread affinity.
  Fix: move all mutations and the call to applyTypeSpecificUpdates into the FxThreadHelper.runAndWait block so the Playlist model update (mPlaylistManager.getBroadcastModel().addBroadcastConfiguration(config) and mPlaylistManager.schedulePlaylistSave()) and any observable property changes occur on the FX thread, then return toDTO(config) after runAndWait completes.
  Refs: src/main/java/io/github/dsheirer/web/service/BroadcastService.java

- [x] BE-040 src/main/java/io/github/dsheirer/web/service/BroadcastService.java
  Problem: The deletion path uses match.get().getName() into broadcastName but doesn't handle null/blank names before calling removeBroadcastChannelAssignments and mPlaylistManager.getBroadcastModel().removeBroadcastConfiguration.
  Fix: add a defensive check around broadcastName (from match.get().getName()) to detect null or blank, and if so log a warning (using the class logger) indicating a config with null/blank name is being deleted, then proceed with removal calls (or skip removeBroadcastChannelAssignments if appropriate), ensuring removeBroadcastChannelAssignments, mPlaylistManager.getBroadcastModel().removeBroadcastConfiguration(match.get()), and mPlaylistManager.schedulePlaylistSave() are still called only when safe.
  Refs: src/main/java/io/github/dsheirer/web/service/BroadcastService.java

- [x] BE-041 src/main/java/io/github/dsheirer/web/service/BroadcastService.java
  Problem: getBroadcastConfig currently calls findByUuid without FX-thread protection causing inconsistent access compared to getAllBroadcastConfigs.
  Fix: modify getBroadcastConfig to execute the findByUuid call on the JavaFX thread using FxThreadHelper.runAndWait (or capture a safe snapshot inside findByUuid), e.g., wrap the findByUuid(...) and subsequent map(this::toDTO) inside FxThreadHelper.runAndWait to ensure reads from the observable list are performed on the FX thread and avoid concurrent modification/stale read issues.
  Refs: src/main/java/io/github/dsheirer/web/service/BroadcastService.java

- [x] BE-042 src/main/java/io/github/dsheirer/web/service/BroadcastService.java
  Problem: The updateBroadcastConfig method mutates the BroadcastConfiguration (calls to config.setName, setHost, setPort, setEnabled and applyTypeSpecificUpdates) on the calling thread which can violate JavaFX thread affinity.
  Fix: move all mutations of config (including the conditional name-existence check that guards setting the name) into the FxThreadHelper.runAndWait block so that config.setName(...), config.setHost(...), config.setPort(...), config.setEnabled(...), and applyTypeSpecificUpdates(config, req) are executed inside the Runnable, while keeping the findByUuid/ broadcastNameExists checks and creation of requestedName on the calling thread as needed; ensure migrateBroadcastChannelAssignments(previousNameFinal, config.getName()) and mPlaylistManager.schedulePlaylistSave() remain inside the runAndWait and return Optional.of(toDTO(config)) after the FX block completes.
  Refs: src/main/java/io/github/dsheirer/web/service/BroadcastService.java

- [x] BE-043 src/main/java/io/github/dsheirer/web/service/CalibrationService.java
  Problem: getStatus currently reads pendingCount and totalCount from CalibrationManager (via CalibrationManager.getInstance and manager.getUncalibrated()/getCalibrationTypes()) before taking the mStateLock, then captures a CalibrationProgressSnapshot under mStateLock, which can yield inconsistent counts if runCalibrationTask mutates manager state.
  Fix: fix by moving the reads of pendingCount and totalCount inside the synchronized(mStateLock) block (alongside creating CalibrationProgressSnapshot and reading mTotalPending) so pendingCount, totalCount and the snapshot are taken atomically relative to mStateLock, ensuring getStatus returns a consistent view.
  Refs: src/main/java/io/github/dsheirer/web/service/CalibrationService.java

- [x] BE-044 src/main/java/io/github/dsheirer/web/service/CalibrationService.java
  Problem: The method runCalibrationTask currently catches Throwable (the catch(Throwable t) block).
  Fix: replace that with a narrower catch for Exception to avoid swallowing JVM Errors — change the catch(Throwable) to catch(Exception e) and log the exception via mLog.error("Unexpected exception during calibration run", e); if you want to still report Errors for visibility, add a separate catch(Error err) that logs at ERROR with a clear unrecoverable message and then rethrow err so JVM-level problems propagate; ensure runCalibrationTask, its use of CalibrationManager.getInstance, publish(messaging), and final cleanup remain unchanged.
  Refs: src/main/java/io/github/dsheirer/web/service/CalibrationService.java

- [x] BE-045 src/main/java/io/github/dsheirer/web/service/ChannelMapService.java
  Problem: In updateChannelMap, avoid creating the snapshot inside the FX thread by either performing the findByUuid lookup before entering FxThreadHelper.runAndWait and passing the found ChannelMap (or empty) into the lambda, or by inlining the live-collection lookup inside the FX-thread without using List.copyOf.
  Fix: updateChannelMap should call findByUuid outside the FxThread for the pre-check (or replace the call with direct mChannelMaps iteration within the lambda), then perform the mutation and call applyRanges, mPlaylistManager.schedulePlaylistSave(), and toDTO on the ChannelMap inside the runAndWait block.
  Refs: src/main/java/io/github/dsheirer/web/service/ChannelMapService.java

- [x] BE-046 src/main/java/io/github/dsheirer/web/service/ChannelService.java
  Problem: The current ChannelService deletion path calls mChannelProcessingManager.stop(channel) and catches ChannelException, but only logs at DEBUG and then proceeds with deletion.
  Fix: change this so failures to stop are surfaced: in the catch for ChannelException (from mChannelProcessingManager.stop(channel) within ChannelService) log the failure at WARN (mLog.warn(..., e)) and abort the deletion flow (either rethrow the ChannelException or return a non-deleted result) so the channel is not removed from the model while processing continues. Ensure the catch references ChannelException and channel.getName()/channel to provide context in the WARN message.
  Refs: src/main/java/io/github/dsheirer/web/service/ChannelService.java

- [x] BE-047 src/main/java/io/github/dsheirer/web/service/IconService.java
  Problem: The deleteIcon method has a mis-indented statement.
  Fix: align the call to deleteManagedFile(managedIconPath) with the rest of the method body so it sits at the same indentation level as the preceding FxThreadHelper.runAndWait(...) call and the surrounding statements in deleteIcon (referencing deleteIcon, deleteManagedFile, mIconModel.removeIcon, and FxThreadHelper.runAndWait to locate the code).
  Refs: src/main/java/io/github/dsheirer/web/service/IconService.java

- [x] BE-048 src/main/java/io/github/dsheirer/web/service/IntegrationService.java
  Problem: The FX thread call blocks the request thread.
  Fix: replace FxThreadHelper.runAndWait(...) with a non-blocking dispatch (e.g., FxThreadHelper.runLater or Platform.runLater) so the HTTP worker isn't tied up during imports, and move all UI/model mutations — mPlaylistManager.getAliasModel().addAliasList, addAliases, mPlaylistManager.getChannelModel().addChannel, and mPlaylistManager.schedulePlaylistSave — inside that non-blocking runnable; if any calling code relies on synchronous completion, adapt it to be asynchronous (return a future/completion callback) or perform minimal, thread-safe pre-checks outside the FX dispatch.
  Refs: src/main/java/io/github/dsheirer/web/service/IntegrationService.java

- [x] BE-049 src/main/java/io/github/dsheirer/web/service/JmbeService.java
  Problem: recordBuildProgress currently assumes external gating via mBuilding.compareAndSet(false, true).
  Fix: make its contract explicit and enforce it: change recordBuildProgress's visibility to private, add a Javadoc stating the precondition that mBuilding must be true (or that only the active build thread may call it), and add a runtime check/assertion at the start of recordBuildProgress (e.g., verify mBuilding.get() is true and throw/LOG and return if not) so the single-writer invariant cannot be violated if the method is ever called from another context; reference mBuilding and mBuildState when updating the docs and checks.
  Refs: src/main/java/io/github/dsheirer/web/service/JmbeService.java

- [x] BE-050 src/main/java/io/github/dsheirer/web/service/JmbeService.java
  Problem: getLatestRelease has a race where multiple threads can see the cache as expired and all call GitHub.getLatestRelease concurrently.
  Fix: fix by performing the expiry check, the remote fetch, and the cache update inside a single synchronized section (or implement double-checked locking where you re-check mReleaseCacheExpiryMs and mCachedRelease inside the synchronized block before calling GitHub.getLatestRelease) so only one thread performs the network call and others reuse mCachedRelease (referencing getLatestRelease, mReleaseCacheExpiryMs, mCachedRelease, RELEASE_CACHE_TTL_MS, and GitHub.getLatestRelease/JmbeCreator.GITHUB_JMBE_RELEASES_URL).
  Refs: src/main/java/io/github/dsheirer/web/service/JmbeService.java

- [x] BE-051 src/main/java/io/github/dsheirer/web/service/MapEntityService.java
  Problem: createEntityId exposes an encoded composite ID but relies on internal constants (NO_ALIAS_LIST, ENTITY_ID_SEPARATOR) and encodeEntityIdComponent rules.
  Fix: add a public static isValidEntityId(String) utility and Javadoc on createEntityId to make the contract explicit. Implement isValidEntityId to split the input by ENTITY_ID_SEPARATOR, verify there are exactly two components, attempt to decode/validate each component using the inverse of encodeEntityIdComponent semantics (treat NO_ALIAS_LIST as allowed alias placeholder and verify alias validity when present), and return false on any parse/validation failure; mark the new method public static and reference NO_ALIAS_LIST, ENTITY_ID_SEPARATOR, encodeEntityIdComponent and createEntityId in the Javadoc so callers know the exact format and validation routine.
  Refs: src/main/java/io/github/dsheirer/web/service/MapEntityService.java

- [x] BE-052 src/main/java/io/github/dsheirer/web/service/PlaylistService.java
  Problem: Remove the TOCTOU check and rely on Files.copy to fail atomically: delete the Files.exists(cloned) pre-check around resolveContainedPath(source.getParent(), filename) and call Files.copy(source, cloned, StandardCopyOption.COPY_ATTRIBUTES) directly (do not pass REPLACE_EXISTING).
  Fix: catch java.nio.file.FileAlreadyExistsException from the copy call and rethrow the same IllegalArgumentException("A playlist named '"+ filename +"' already exists") to preserve existing behavior, using the cloned variable and resolveContainedPath/source names to locate the code.
  Refs: src/main/java/io/github/dsheirer/web/service/PlaylistService.java

- [x] BE-053 src/main/java/io/github/dsheirer/web/service/SystemService.java
  Problem: The method ensureStartTimeInitialized contains an unreachable check because mStartTimeMs is already set at construction.
  Fix: remove the ensureStartTimeInitialized method and all its invocations (references to ensureStartTimeInitialized) and rely on the existing @PostConstruct initialization of mStartTimeMs, or alternatively set mStartTimeMs to 0 at declaration if you intend deferred init—prefer deleting ensureStartTimeInitialized and its calls to eliminate dead code.
  Refs: src/main/java/io/github/dsheirer/web/service/SystemService.java

- [x] BE-054 src/main/java/io/github/dsheirer/web/service/TunerService.java
  Problem: The code calls dt.getTuner().getTunerController() without checking for a null tuner, risking an NPE if the tuner isn't started.
  Fix: update the caller (in TunerService where var controller = dt.getTuner().getTunerController()) to guard like the setFrequency method: first check dt.getTuner() != null (and return or throw a controlled error if null), then obtain getTunerController(); mirror the null-guard pattern used in setFrequency to ensure safe access to the tuner controller.
  Refs: src/main/java/io/github/dsheirer/web/service/TunerService.java

- [x] BE-055 src/main/java/io/github/dsheirer/web/service/TunerService.java
  Problem: The code resets dto.setControlReadError(false) and dto.setControlReadErrorMessage(null) inside the Rsp2-specific block which can mask errors detected earlier in the RSP base-read block.
  Fix: change to aggregate success across both reads: do not clear controlReadError/controlReadErrorMessage at the start of the Rsp2 handling (remove those two calls inside the Rsp2 block), introduce a local boolean (e.g., controlReadSuccess) initialized from dto.getControlReadError() or true/false as appropriate, update it only if both the earlier base-read logic and the Rsp2 try succeed, and only clear dto.setControlReadError(false)/setControlReadErrorMessage(null) after all reads complete successfully (or set dto.setControlReadError(true) and message on any catch), referencing the Rsp2TunerController-handling block and dto setters/getters (setControlReadError, setControlReadErrorMessage, setBiasTEnabled, setAntennaSelection) when making the change.
  Refs: src/main/java/io/github/dsheirer/web/service/TunerService.java


## Frontend

- [x] FE-001 web/src/components/audio/AudioPlayer.tsx
  Problem: The mute toggle button in AudioPlayer.tsx (the button that calls setMuted(!muted) and uses the muted state) needs an explicit aria-label for screen readers.
  Fix: update that button element to include an aria-label attribute that reflects the current action (e.g., aria-label={muted ? 'Unmute' : 'Mute'}) while keeping the existing title and onClick behavior intact so assistive tech announces the control correctly.
  Refs: web/src/components/audio/AudioPlayer.tsx

- [x] FE-002 web/src/components/common/ConfirmationModal.tsx
  Problem: The Tab wrap logic in the modal's keydown handler (inside ConfirmationModal.tsx) misses boundary cases so Tab from confirmButtonRef.current and Shift+Tab from cancelButtonRef.current don't wrap.
  Fix: update the handler that checks event.key === 'Tab' (the onKeyDown/keydown function using confirmButtonRef and cancelButtonRef) to add explicit branches: if !event.shiftKey && activeElement === confirmButtonRef.current then preventDefault() and move focus to cancelButtonRef.current, and if event.shiftKey && activeElement === cancelButtonRef.current then preventDefault() and move focus to confirmButtonRef.current, keeping the existing other branches intact so focus cycles correctly in both directions.
  Refs: web/src/components/common/ConfirmationModal.tsx

- [x] FE-003 web/src/components/spectrum/SpectrumControls.tsx
  Problem: Remove the redundant clamping in the slider onChange handler: currently the input handler wraps Number(e.target.value) with Math.max/Math.min even though the input has min="0" and max="0.95".
  Fix: replace the handler in the SpectrumControls component so onChange calls onSmoothingChange(Number(e.target.value)) (referencing clampedSmoothing and onSmoothingChange) and rely on the input's min/max to constrain values.
  Refs: web/src/components/spectrum/SpectrumControls.tsx

- [x] FE-004 web/src/hooks/useAudioStream.ts
  Problem: The effect in useAudioStream.ts calls stopStream both in the effect body and in the cleanup, causing duplicate calls when playing toggles.
  Fix: change the effect so it only calls startStream(...) when playing is true (and omit the else stopStream() in the body), relying on the returned cleanup to call stopStream() when the effect re-runs or unmounts; update the useEffect that references startStream and stopStream accordingly to avoid double-invocation.
  Refs: web/src/hooks/useAudioStream.ts

- [x] FE-005 web/src/pages/AliasList.tsx
  Problem: Extract the duplicate color validation logic into a small helper function isValidColorHex(value: string): boolean and use it in the AliasList validation instead of the inline ternary.
  Fix: specifically, replace the current code that computes colorHex and calls COLOR_HEX_RE.test(colorHex.startsWith('#') ? colorHex : `#${colorHex}`) with a call to isValidColorHex(normalizeColorHex(draft.colorHex) || draft.colorHex) or similar so you reuse normalizeColorHex and COLOR_HEX_RE and make the check clearer and reusable.
  Refs: web/src/pages/AliasList.tsx

- [x] FE-006 web/src/pages/Broadcasts.tsx
  Problem: The manual dirty-navigation logic (serializedDraft/useMemo, isDirtyRef, useBlocker-based blocker, the effect toggling setNavigationConfirmOpen, and the confirmBlockedNavigation/cancelBlockedNavigation functions) duplicates the new hook.
  Fix: replace that block by calling useDirtyGuard(isDirty) and use its returned names (navigationConfirmOpen, confirmNavigation, cancelNavigation) in place of setNavigationConfirmOpen/confirmBlockedNavigation/cancelBlockedNavigation, and remove isDirtyRef, blocker, the blocker effect, and the beforeunload-related manual wiring; keep serializeBroadcastDraft and the isDirty boolean calculation but delegate all blocking/confirm behavior to useDirtyGuard.
  Refs: web/src/pages/Broadcasts.tsx

- [x] FE-007 web/src/pages/Broadcasts.tsx
  Problem: The rollback currently calls broadcastsApi.update(savedConfig.id, buildRequestFromConfig(previousConfig)) which will include nulls for write-only fields (apiKey/password) and can clear existing secrets.
  Fix: change the rollback to omit write-only secret fields instead of sending them—i.e., detect apiKey/password in the object returned by buildRequestFromConfig(previousConfig) and remove those properties before calling broadcastsApi.update, or use a new helper (e.g., buildRollbackRequestWithoutSecrets) to construct the request; keep the throw of BroadcastAliasSyncError with savedConfig, aliasSyncError, rollbackError, wasCreate unchanged.
  Refs: web/src/pages/Broadcasts.tsx

- [x] FE-008 web/src/pages/ChannelDetail.tsx
  Problem: The current messageHistoryKey function builds a string key by joining fields with '|' which can collide if message.summary or message.identifiers include that character.
  Fix: update messageHistoryKey (accepting MessageHistoryDTO) to produce an unambiguous key by serializing the object instead of joining with a pipe — e.g., build a stable object of the used fields (timestamp normalized, protocol, valid, timeslot, summary, identifiers) and return JSON.stringify(...) or use a non-printable delimiter like '\0' when serializing to ensure unique, collision-free keys for React reconciliation.
  Refs: web/src/pages/ChannelDetail.tsx

- [x] FE-009 web/src/pages/ChannelMaps.tsx
  Problem: The comparator and related comparisons in ChannelMaps.tsx are using redundant Number(...) casts on values already typed as numbers (EditableChannelMapRange.range.first and .last).
  Fix: remove the Number(...) wrappers in the .sort comparator (the .sort((left, right) => ...) call) and in the other comparison using Number(...).last so the code compares left.range.first and right.range.first (and left.range.last/right.range.last) directly, preserving existing typing and behavior.
  Refs: web/src/pages/ChannelMaps.tsx

- [x] FE-010 web/src/pages/Diagnostics.tsx
  Problem: The catch blocks in downloadProcessingReport (the earlier async function) and downloadThreadDump currently discard the caught error.
  Fix: update both catch clauses to accept the error (e) and log it (e.g., console.error('downloadProcessingReport error', e) or use the app logger if available) before calling setErr('...') so diagnostic details are preserved while still showing the user-friendly message; refer to the functions downloadProcessingReport, downloadThreadDump, setErr and diagnosticsApi.downloadThreadDump to locate the spots to change.
  Refs: web/src/pages/Diagnostics.tsx

- [x] FE-011 web/src/pages/EventTable.tsx
  Problem: The since-window cutoff (sinceMs computed by useMemo using resolveSinceMs) can become stale between memo runs, so update the dependency for the sinceMs computation to include a ticking value (e.g., a small "now" or "timeTick" state updated via setInterval) so resolveSinceMs(sinceWindow) is recomputed periodically.
  Fix: then ensure filteredEvents (which uses matchesEventTextFilter with sinceMs) and stampedEvents (stampEvents) will re-run accordingly by keeping sinceMs in their dependency arrays.
  Refs: web/src/pages/EventTable.tsx

- [x] FE-012 web/src/pages/IconManager.tsx
  Problem: The component IconManager uses many related useState hooks (searchTerm, selectedIconName, editorMode, draft, mutationError, confirmingIcon, previewUrls, draftPreviewUrl, createdUrlsRef) which can be consolidated into a single useReducer-driven state to improve maintainability.
  Fix: refactor IconManager to introduce a reducer (e.g., iconManagerReducer) and an initial state (derived from createEmptyDraft and current defaults), move state updates currently done via setSearchTerm/setSelectedIconName/setEditorMode/setDraft/setMutationError/setConfirmingIcon/setPreviewUrls/setDraftPreviewUrl/createdUrlsRef to dispatch actions (e.g., {type: 'setSearchTerm', payload}, {type: 'setDraft', payload}, etc.), and update all handlers and effects to use dispatch and the reducer-managed state instead of individual setters while preserving existing behavior and types.
  Refs: web/src/pages/IconManager.tsx

- [x] FE-013 web/src/pages/NowPlaying.tsx
  Problem: The callKey function can collide for calls identical down to timeStart.
  Fix: update callKey (function callKey and any uses) to include a server-unique identifier from CallDTO (e.g., callId, uuid, or similar unique field) so the base key is globally unique; if the DTO already exposes callId/uuid, append it to the template string (preserving existing fields) and ensure consumers that rely on callKey continue to work with the extended key.
  Refs: web/src/pages/NowPlaying.tsx

- [x] FE-014 web/src/pages/PlaylistManager.tsx
  Problem: The reload confirmation modal lacks the restoreFocusTo prop used by the delete modal, causing inconsistent focus behavior.
  Fix: update the rendering that uses reloadConfirmOpen and ConfirmationModal to capture the trigger element reference (mirror the pattern used for the delete modal) and pass that reference into ConfirmationModal via its restoreFocusTo prop, and ensure onCancel sets setReloadConfirmOpen(false) while restoreFocusTo points to the original trigger element so focus returns correctly after cancel or close (references: reloadConfirmOpen, ConfirmationModal, setReloadConfirmOpen, reloadMutation, errors.reload).
  Refs: web/src/pages/PlaylistManager.tsx

- [x] FE-015 web/src/store/stompStore.ts
  Problem: The catch block double-increments the generation: you already computed const generation = state.generation + 1 in connect.
  Fix: in the error handler replace the incrementing expression (currentState.generation + 1) with the captured generation so the state reset uses the same generation you set earlier. Update the set(...) call inside the catch to return { client: null, connected: false, connecting: false, generation } when isCurrentClient(currentState, client, generation) is true (references: connect, client.activate, generation, isCurrentClient, set).
  Refs: web/src/store/stompStore.ts

- [x] FE-016 web/src/utils/deepEqual.test.ts
  Problem: Add unit tests to cover primitive equality and empty container edge cases for the deepEqual function: add assertions verifying deepEqual handles null vs undefined, equal/unequal numbers and strings, and that empty objects ({}) and empty arrays ([]) compare correctly to identical and non-identical counterparts.
  Fix: update deepEqual.test.ts to include these cases alongside the existing tests so the behavior for primitives and empty containers is explicitly validated.
  Refs: web/src/utils/deepEqual.test.ts

- [x] FE-017 web/src/utils/recordings.ts
  Problem: The conditional duplicates the insertion call.
  Fix: refactor the block in the function handling insertion so you remove the duplicate splice by always performing splice(findInsertIndex(next, incoming), 0, incoming) after optionally removing the existing item when existingIndex >= 0. Use the existing symbols (existingIndex, next, findInsertIndex, incoming) so the logic becomes: if existingIndex >= 0 then next.splice(existingIndex, 1); then call next.splice(findInsertIndex(next, incoming), 0, incoming).
  Refs: web/src/utils/recordings.ts

- [x] FE-018 web/src/utils/routing.ts
  Problem: The current validation after decodeURIComponent (variables decoded and decodedLower) can miss multi-encoded or mixed-case sequences.
  Fix: update the logic in the routing function to either recursively decode until the value is stable or immediately reject any decoded path that still contains '%' or percent-encoding patterns (e.g., /%[0-9a-fA-F]{2}/) or backslash characters; ensure you run the same checks (startsWith '/', not starting '//', no '\\', and no '%5c' variants via case-insensitive test) against the fully-normalized value produced by repeated decoding, and fall back to '/dashboard' on any failure or if the decoded path contains '%' or matches a percent-encoding regex.
  Refs: web/src/utils/routing.ts

- [x] FE-019 web/src/validators/map.ts
  Problem: The isLatitudeInRange and isLongitudeInRange functions redundantly call Number.isFinite even though callers already ensure finiteness via isFiniteNumber.
  Fix: update these helpers (isLatitudeInRange, isLongitudeInRange) to remove the Number.isFinite checks and only validate the numeric bounds (lat between -90 and 90, lon between -180 and 180), leaving callers that call isFiniteNumber + the range helpers unchanged.
  Refs: web/src/validators/map.ts


## Tests

- [x] TEST-001 src/test/java/io/github/dsheirer/audio/convert/MP3AudioConverterReuseTest.java
  Problem: In MP3AudioConverterReuseTest, avoid calling first.get(0)/second.get(0) directly after assertFalse(first.isEmpty()) because an assertion-disabled run or swallowed assertion could cause IndexOutOfBoundsException.
  Fix: instead, replace the two-step pattern by asserting the list has size>0 (e.g., assertTrue(first.size() > 0, ...) and assertTrue(second.size() > 0, ...)) or use an assertion that both checks emptiness and retrieves the element in one logical step before assigning firstChunk and secondChunk so the test fails with a clear message rather than an OOB exception.
  Refs: src/test/java/io/github/dsheirer/audio/convert/MP3AudioConverterReuseTest.java

- [x] TEST-002 src/test/java/io/github/dsheirer/web/CorsOriginParserTest.java
  Problem: Tests currently miss single-origin and trailing-slash edge cases.
  Fix: add two focused unit tests to CorsOriginParserTest that exercise CorsOriginParser.parseAllowedOrigins and CorsOriginParser.normalizeAllowedOrigins: (1) a single-origin input like "https://example.com" should return a single-item array and a stable normalized string; (2) inputs differing only by a trailing slash like "http://example.com/" vs "http://example.com" should be normalized/deduplicated to the same canonical form (assert equals and dedupe behavior). Ensure test names reflect the case (e.g., parseAllowedOrigins_singleOrigin_returnsSingleEntry and normalizeAllowedOrigins_trailingSlash_isNormalized) and use assertArrayEquals/assertEquals against the expected canonical values.
  Refs: src/test/java/io/github/dsheirer/web/CorsOriginParserTest.java

- [x] TEST-003 src/test/java/io/github/dsheirer/web/bridge/WebEventBridgeServiceTest.java
  Problem: The test's timing parameters are inconsistent: MAX_EVENT_LATENCY_MS (2000) + EXTRA_LATENCY_MARGIN_MS (3000) yields a 5000ms tolerance, but the latch.await uses MAX_EVENT_LATENCY_MS * 2 (4000ms), which can cause a premature timeout.
  Fix: update the latch await to match or exceed the full tolerance (e.g., use MAX_EVENT_LATENCY_MS + EXTRA_LATENCY_MARGIN_MS or a separate constant like TOTAL_EVENT_TIMEOUT_MS), or add a clear comment explaining why using MAX_EVENT_LATENCY_MS * 2 is safe; reference the constants MAX_EVENT_LATENCY_MS and EXTRA_LATENCY_MARGIN_MS, the eventBatchMs configuration, and the latch.await call when making the change.
  Refs: src/test/java/io/github/dsheirer/web/bridge/WebEventBridgeServiceTest.java

- [x] TEST-004 src/test/java/io/github/dsheirer/web/controller/AuthControllerTest.java
  Problem: Several test methods (e.g., refresh_rateLimited_returns429, and the other test methods around the refresh tests) use tab characters for indentation while the rest of the file uses spaces.
  Fix: change those method bodies to use the same space-based indentation as the file (replace leading tabs with the project's configured number of spaces) so formatting is consistent and CI style checks won't fail—ensure you update the indentation for the entire method blocks (including annotations and chained calls like mMvc.perform(...).andExpect(...)) to match the rest of the file.
  Refs: src/test/java/io/github/dsheirer/web/controller/AuthControllerTest.java

- [x] TEST-005 src/test/java/io/github/dsheirer/web/controller/ChannelControllerTest.java
  Problem: Add two unit tests for stopChannel to mirror startChannel: create stopChannel_returns200_whenAllowed which stubs mMockChannelService.stopChannel("channel-1") to return Optional.of(new ChannelDTO(...)) and asserts mMvc.perform(post("/api/v1/channels/channel-1/stop")) yields status().isOk() and verify(mMockChannelService, times(1)).stopChannel(eq("channel-1")).
  Fix: and create stopChannel_returns404_whenNotFound which stubs mMockChannelService.stopChannel("channel-1") to return Optional.empty(), asserts status().isNotFound(), and verifies stopChannel was called once; ensure you use the same ChannelDTO constructor and request path as existing startChannel tests and keep the rate limiter mock out of these new tests.
  Refs: src/test/java/io/github/dsheirer/web/controller/ChannelControllerTest.java

- [x] TEST-006 src/test/java/io/github/dsheirer/web/controller/EventControllerTest.java
  Problem: The builder chain formatting in the test setup is inconsistent: align the `.setControllerAdvice(new GlobalExceptionHandler())` call with the other chained methods so it matches the indentation style used for `MockMvcBuilders` and `.standaloneSetup(new EventController(mMockEventService))`.
  Fix: update the indentation around `mMvc = MockMvcBuilders... .standaloneSetup(...) .setControllerAdvice(...) .build();` to a consistent vertical alignment to improve readability.
  Refs: src/test/java/io/github/dsheirer/web/controller/EventControllerTest.java

- [x] TEST-007 src/test/java/io/github/dsheirer/web/controller/MapControllerTest.java
  Problem: The tests updateView_invalidLatitude_returns422 and updateView_invalidZoom_returns422 currently only assert status 422.
  Fix: extend each mMvc.perform(...) assertion chain to also validate the problem-detail response body (e.g., add jsonPath assertions such as jsonPath("$.detail").exists() and/or jsonPath("$.type").value(...) mirroring the 404 test) so schema/regression issues are caught; keep the existing verify(mMockMapEntityService, never()).updateMapView(...) checks intact.
  Refs: src/test/java/io/github/dsheirer/web/controller/MapControllerTest.java

- [x] TEST-008 src/test/java/io/github/dsheirer/web/dto/AliasIdentifierDTOTest.java
  Problem: Tests in AliasIdentifierDTOTest create a new ValidatorFactory per test using try-with-resources while other tests (e.g., ChannelRequestDTOTest) use a shared ValidatorFactory set up/teardown with @BeforeAll/@AfterAll.
  Fix: change AliasIdentifierDTOTest to use a shared ValidatorFactory and Validator initialized in a @BeforeAll static method and closed in an @AfterAll static method to match the shared-pattern (replace per-test try-with-resources blocks used in test methods talkgroup_requiresProtocolAndValue, esn_requiresEsnField, talkgroupRange_requiresOrderedBounds, validTalkgroup_hasNoViolations with using a class-level factory/validator).
  Refs: src/test/java/io/github/dsheirer/web/dto/AliasIdentifierDTOTest.java

- [x] TEST-009 src/test/java/io/github/dsheirer/web/dto/MapEntityDTOTest.java
  Problem: Add a unit test that verifies MapEntityDTO#setTrackHistory handles a null input by treating it as an empty, immutable list: create a MapEntityDTO, call dto.setTrackHistory(null), assert dto.getTrackHistory() equals List.of(), and assert that calling dto.getTrackHistory().add(new MapTrackPointDTO(...)) throws UnsupportedOperationException.
  Fix: reference MapEntityDTO, setTrackHistory, getTrackHistory and MapTrackPointDTO in the test.
  Refs: src/test/java/io/github/dsheirer/web/dto/MapEntityDTOTest.java

- [x] TEST-010 src/test/java/io/github/dsheirer/web/dto/RadioReferenceLoginRequestDTOTest.java
  Problem: Confirm whether username redaction in RadioReferenceLoginRequestDTO.toString() is intentional/documented.
  Fix: then update the test method to both assert the redaction (keep assertFalse(rendered.contains("demo")) and assertFalse(rendered.contains("super-secret"))) and add positive assertions that the output includes the DTO identifier and the storeCredentials value (e.g., assertTrue(rendered.contains("RadioReferenceLoginRequestDTO")) and assertTrue(rendered.toLowerCase().contains("storecredentials=true") || rendered.toLowerCase().contains("storecredentials=false"))); edit the test method toString_redactsPassword in RadioReferenceLoginRequestDTOTest and, if needed, adjust RadioReferenceLoginRequestDTO.toString() to ensure it emits the DTO type and storeCredentials field while still redacting password/username per policy.
  Refs: src/test/java/io/github/dsheirer/web/dto/RadioReferenceLoginRequestDTOTest.java

- [x] TEST-011 src/test/java/io/github/dsheirer/web/dto/RadioReferenceLoginRequestDTOTest.java
  Problem: The test is brittle because it asserts the internal field name "mPassword=''".
  Fix: update RadioReferenceLoginRequestDTOTest.toString_handlesNullAndEmptyCredentials to assert behavior instead of implementation details by replacing the assertFalse(emptyRendered.contains("mPassword=''")) check with a check that the rendered string does not expose an empty password value (for example assertFalse(emptyRendered.contains("=''")) or assertFalse(emptyRendered.toLowerCase().contains("password="))) while keeping the existing assertions that the output is non-null and contains "[REDACTED]".
  Refs: src/test/java/io/github/dsheirer/web/dto/RadioReferenceLoginRequestDTOTest.java

- [x] TEST-012 src/test/java/io/github/dsheirer/web/security/JwtServiceTest.java
  Problem: Add symmetric unit tests in JwtServiceTest to cover null/blank input validation for generateRefreshToken and generateQueryToken like the existing generateAccessToken tests: add tests generateRefreshToken_rejectsNullUsername, generateRefreshToken_rejectsBlankUsername, generateQueryToken_rejectsNullUsername, and generateQueryToken_rejectsBlankUsername that assert NullPointerException for null and IllegalArgumentException for blank inputs when calling mJwtService.generateRefreshToken(...) and mJwtService.generateQueryToken(...), mirroring the assertions used in generateAccessToken_rejectsNullUsername and generateAccessToken_rejectsBlankUsername.
  Fix: Verify the current implementation and apply the requested change if the finding is still valid.
  Refs: src/test/java/io/github/dsheirer/web/security/JwtServiceTest.java

- [x] TEST-013 src/test/java/io/github/dsheirer/web/security/MutationRateLimiterTest.java
  Problem: The test tryAcquire_nullClientKeyFallsBackToUnknownBucket relies on an implementation detail that null maps to the literal "unknown".
  Fix: update it to only assert null's rate-limiting behavior: in the MutationRateLimiterTest method tryAcquire_nullClientKeyFallsBackToUnknownBucket, remove the assertion that checks the "unknown" bucket and instead call limiter.tryAcquire((String)null) three times asserting true, true, then false (or otherwise assert the third null acquisition fails), so the test verifies null is rate-limited without depending on the internal fallback key string used by MutationRateLimiter.
  Refs: src/test/java/io/github/dsheirer/web/security/MutationRateLimiterTest.java


## E2E And Tooling

- [x] E2E-001 web/e2e/auth-and-diagnostics.spec.ts
  Problem: The signIn helper builds a RegExp from redirectTo without escaping, which can break if routes contain regex metacharacters.
  Fix: update the signIn function to escape regex-special characters in redirectTo before constructing new RegExp (i.e., transform redirectTo to an escaped string and then use that escaped string when creating the RegExp for the await expect(page).toHaveURL(...) assertion) so the URL assertion only matches the literal path.
  Refs: web/e2e/auth-and-diagnostics.spec.ts

- [x] E2E-002 web/e2e/ui-features.spec.ts
  Problem: The selector used with page.getByRole('button', { name: /Mute/ }) is too permissive and may match "Unmute".
  Fix: update the name matcher to an anchored, case-insensitive regex (e.g., match the exact label) so the muteButton variable targets the correct button. Locate the call to page.getByRole in the test (the muteButton declaration) and replace the loose /Mute/ matcher with an anchored regex that only matches the exact "Mute" label (keep subsequent checks using initialTitle unchanged).
  Refs: web/e2e/ui-features.spec.ts

- [x] E2E-003 web/playwright.config.ts
  Problem: The Gradle command in webServer.command is hardcoded to -Psdrtrunk.web.port=18080 while baseURL (used for webServer.url) can be overridden.
  Fix: parse baseURL (the baseURL variable) with the URL constructor to extract its port (or derive a sensible default if none), assign that to a local port variable, and interpolate that port into the command string instead of 18080 (update the webServer.command expression that lives under shouldManageServer). Ensure the parsing handles missing port by falling back to the original default (18080) or protocol-based defaults and preserve existing env and javaToolOptions behavior.
  Refs: web/playwright.config.ts
