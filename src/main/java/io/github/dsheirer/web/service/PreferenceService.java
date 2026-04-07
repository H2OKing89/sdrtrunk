/*
 * *****************************************************************************
 * Copyright (C) 2014-2026 Dennis Sheirer
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>
 * ****************************************************************************
 */

package io.github.dsheirer.web.service;

import io.github.dsheirer.audio.convert.InputAudioFormat;
import io.github.dsheirer.audio.convert.MP3Setting;
import io.github.dsheirer.preference.TimestampFormat;
import io.github.dsheirer.preference.UserPreferences;
import io.github.dsheirer.preference.directory.DirectoryPreference;
import io.github.dsheirer.preference.duplicate.CallManagementPreference;
import io.github.dsheirer.preference.event.DecodeEventPreference;
import io.github.dsheirer.preference.identifier.IntegerFormat;
import io.github.dsheirer.preference.identifier.TalkgroupFormatPreference;
import io.github.dsheirer.preference.mp3.MP3Preference;
import io.github.dsheirer.preference.playback.PlaybackPreference;
import io.github.dsheirer.preference.record.RecordPreference;
import io.github.dsheirer.preference.source.ChannelizerType;
import io.github.dsheirer.preference.source.TunerPreference;
import io.github.dsheirer.preference.web.WebServerPreference;
import io.github.dsheirer.gui.preference.tuner.RspDuoSelectionMode;
import io.github.dsheirer.protocol.Protocol;
import io.github.dsheirer.record.RecordFormat;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Service facade that exposes selected user preferences as key-value maps
 * for {@code GET /api/v1/preferences/{category}} and
 * {@code PUT /api/v1/preferences/{category}}.
 *
 * <p>Supported categories: {@code directories}, {@code web}, {@code application},
 * {@code display}, {@code calls}, {@code recording}, {@code mp3}, {@code tuners}, {@code audio},
 * {@code talkgroups}.
 */
public class PreferenceService
{
    private static final Logger mLog = LoggerFactory.getLogger(PreferenceService.class);
    private static final int MIN_CHANNEL_AUTO_START_TIMEOUT_SECONDS = 0;
    // Keep the REST validation aligned with the ApplicationPreferenceEditor spinner range.
    private static final int MAX_CHANNEL_AUTO_START_TIMEOUT_SECONDS = 30;

    private static final Set<String> SUPPORTED_CATEGORIES = Set.of(
            "directories", "web", "application",
            "display", "calls", "recording", "mp3", "tuners", "audio", "talkgroups"
    );

    private final UserPreferences mUserPreferences;

    public PreferenceService(UserPreferences userPreferences)
    {
        mUserPreferences = Objects.requireNonNull(userPreferences, "userPreferences must not be null");
    }

    /** Returns the names of all supported preference categories. */
    public Set<String> getCategories()
    {
        return Set.copyOf(SUPPORTED_CATEGORIES);
    }

    /**
     * Returns a key-value snapshot of the specified preference category.
     *
     */
    public Optional<Map<String, Object>> getPreferences(String category)
    {
        if(category == null)
        {
            return Optional.empty();
        }

        return Optional.ofNullable(switch(category.toLowerCase(java.util.Locale.ROOT))
        {
            case "directories" -> getDirectoriesPreferences();
            case "web"         -> getWebPreferences();
            case "application" -> getApplicationPreferences();
            case "display"     -> getDisplayPreferences();
            case "calls"       -> getCallsPreferences();
            case "recording"   -> getRecordingPreferences();
            case "mp3"         -> getMp3Preferences();
            case "tuners"      -> getTunersPreferences();
            case "audio"       -> getAudioPreferences();
            case "talkgroups"  -> getTalkgroupsPreferences();
            default -> null;
        });
    }

    /**
     * Applies a key-value map of updates to the specified preference category.
     *
     * @return the updated preference snapshot
     */
    public Optional<Map<String, Object>> updatePreferences(String category, Map<String, Object> updates)
    {
        if(category == null)
        {
            return Optional.empty();
        }

        switch(category.toLowerCase(java.util.Locale.ROOT))
        {
            case "directories" -> applyDirectoriesUpdates(updates);
            case "web"         -> applyWebUpdates(updates);
            case "application" -> applyApplicationUpdates(updates);
            case "display"     -> applyDisplayUpdates(updates);
            case "calls"       -> applyCallsUpdates(updates);
            case "recording"   -> applyRecordingUpdates(updates);
            case "mp3"         -> applyMp3Updates(updates);
            case "tuners"      -> applyTunersUpdates(updates);
            case "audio"       -> applyAudioUpdates(updates);
            case "talkgroups"  -> applyTalkgroupsUpdates(updates);
            default -> {
                return Optional.empty();
            }
        }
        return getPreferences(category);
    }

    // ── Category readers ──────────────────────────────────────────────────────

    private Map<String, Object> getDirectoriesPreferences()
    {
        DirectoryPreference dirs = mUserPreferences.getDirectoryPreference();
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("applicationLogs", dirs.getDirectoryApplicationLog().toAbsolutePath().toString());
        map.put("recordings", dirs.getDirectoryRecording().toAbsolutePath().toString());
        map.put("eventLogs", dirs.getDirectoryEventLog().toAbsolutePath().toString());
        map.put("screenCaptures", dirs.getDirectoryScreenCapture().toAbsolutePath().toString());
        map.put("playlists", dirs.getDirectoryPlaylist().toAbsolutePath().toString());
        map.put("streaming", dirs.getDirectoryStreaming().toAbsolutePath().toString());
        return map;
    }

    private Map<String, Object> getWebPreferences()
    {
        WebServerPreference web = mUserPreferences.getWebServerPreference();
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("enabled", web.isEnabled());
        map.put("port", web.getPort());
        map.put("bindAddress", web.getBindAddress());
        map.put("authEnabled", web.isAuthEnabled());
        map.put("username", web.getUsername());
        map.put("httpsEnabled", web.isHttpsEnabled());
        map.put("keystorePath", web.getKeystorePath());
        map.put("fxDispatchTimeoutMs", web.getFxDispatchTimeoutMs());
        map.put("mutationRateLimitRps", web.getMutationRateLimitRps());
        map.put("eventBatchMs", web.getEventBatchMs());
        return map;
    }

    private Map<String, Object> getApplicationPreferences()
    {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("channelAutoStartTimeout", mUserPreferences.getApplicationPreference().getChannelAutoStartTimeout());
        map.put("automaticDiagnosticMonitoring", mUserPreferences.getApplicationPreference().isAutomaticDiagnosticMonitoring());
        return map;
    }

    // ── Category writers ──────────────────────────────────────────────────────

    private void applyDirectoriesUpdates(Map<String, Object> updates)
    {
        DirectoryPreference dirs = mUserPreferences.getDirectoryPreference();
        applyString(updates, "applicationLogs", v -> parseAndSetDirectory(v, dirs::setDirectoryApplicationLogs, "applicationLogs"));
        applyString(updates, "recordings",      v -> parseAndSetDirectory(v, dirs::setDirectoryRecording,       "recordings"));
        applyString(updates, "eventLogs",       v -> parseAndSetDirectory(v, dirs::setDirectoryEventLogs,       "eventLogs"));
        applyString(updates, "screenCaptures",  v -> parseAndSetDirectory(v, dirs::setDirectoryScreenCapture,  "screenCaptures"));
        applyString(updates, "playlists",       v -> parseAndSetDirectory(v, dirs::setDirectoryPlaylist,       "playlists"));
        applyString(updates, "streaming",       v -> parseAndSetDirectory(v, dirs::setDirectoryStreaming,      "streaming"));
    }

    private void parseAndSetDirectory(String value, Consumer<Path> setter, String fieldName)
    {
        if(value == null)
        {
            throw new IllegalArgumentException("Invalid path for " + fieldName + ": null");
        }
        try
        {
            setter.accept(Paths.get(value));
        }
        catch(InvalidPathException e)
        {
            throw new IllegalArgumentException("Invalid path for " + fieldName + ": " + value, e);
        }
    }

    private void applyWebUpdates(Map<String, Object> updates)
    {
        WebServerPreference web = mUserPreferences.getWebServerPreference();
        applyBoolean(updates, "enabled", web::setEnabled);
        applyInt(updates, "port", v -> {
            if(v < 0 || v > 65535)
            {
                throw new IllegalArgumentException("port must be 0–65535 (0 = OS-assigned ephemeral port)");
            }
            web.setPort(v);
        });
        applyString(updates, "bindAddress", web::setBindAddress);
        applyBoolean(updates, "authEnabled", web::setAuthEnabled);
        applyString(updates, "username", web::setUsername);
        applyBoolean(updates, "httpsEnabled", web::setHttpsEnabled);
        applyString(updates, "keystorePath", web::setKeystorePath);
        applyInt(updates, "fxDispatchTimeoutMs", v -> {
            if(v <= 0)
            {
                throw new IllegalArgumentException("fxDispatchTimeoutMs must be > 0");
            }
            web.setFxDispatchTimeoutMs(v);
        });
        applyInt(updates, "mutationRateLimitRps", v -> {
            if(v <= 0)
            {
                throw new IllegalArgumentException("mutationRateLimitRps must be > 0");
            }
            web.setMutationRateLimitRps(v);
        });
        applyInt(updates, "eventBatchMs", v -> {
            if(v < 0)
            {
                throw new IllegalArgumentException("eventBatchMs must be >= 0");
            }
            web.setEventBatchMs(v);
        });
    }

    private void applyApplicationUpdates(Map<String, Object> updates)
    {
        applyInt(updates, "channelAutoStartTimeout", v -> {
            if(v < MIN_CHANNEL_AUTO_START_TIMEOUT_SECONDS || v > MAX_CHANNEL_AUTO_START_TIMEOUT_SECONDS)
            {
                throw new IllegalArgumentException("channelAutoStartTimeout must be between 0 and 30");
            }
            mUserPreferences.getApplicationPreference().setChannelAutoStartTimeout(v);
        });
        applyBoolean(updates, "automaticDiagnosticMonitoring",
                mUserPreferences.getApplicationPreference()::setAutomaticDiagnosticMonitoring);
    }

    // ── New category readers ──────────────────────────────────────────────────

    private Map<String, Object> getDisplayPreferences()
    {
        DecodeEventPreference p = mUserPreferences.getDecodeEventPreference();
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("timestampFormat", p.getTimestampFormat().name());
        return map;
    }

    private Map<String, Object> getCallsPreferences()
    {
        CallManagementPreference p = mUserPreferences.getCallManagementPreference();
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("duplicateCallDetectionByTalkgroupEnabled", p.isDuplicateCallDetectionByTalkgroupEnabled());
        map.put("duplicateCallDetectionByRadioEnabled",     p.isDuplicateCallDetectionByRadioEnabled());
        map.put("duplicatePlaybackSuppressionEnabled",      p.isDuplicatePlaybackSuppressionEnabled());
        map.put("duplicateRecordingSuppressionEnabled",     p.isDuplicateRecordingSuppressionEnabled());
        map.put("duplicateStreamingSuppressionEnabled",     p.isDuplicateStreamingSuppressionEnabled());
        return map;
    }

    private Map<String, Object> getRecordingPreferences()
    {
        RecordPreference p = mUserPreferences.getRecordPreference();
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("audioRecordFormat", p.getAudioRecordFormat().name());
        return map;
    }

    private Map<String, Object> getMp3Preferences()
    {
        MP3Preference p = mUserPreferences.getMP3Preference();
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("mp3Setting",      p.getMP3Setting().name());
        map.put("audioSampleRate", p.getAudioSampleRate().name());
        return map;
    }

    private Map<String, Object> getTunersPreferences()
    {
        TunerPreference p = mUserPreferences.getTunerPreference();
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("channelizerType",    p.getChannelizerType().name());
        map.put("rspDuoSelectionMode", p.getRspDuoTunerMode().name());
        return map;
    }

    private Map<String, Object> getAudioPreferences()
    {
        PlaybackPreference p = mUserPreferences.getPlaybackPreference();
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("useAudioSegmentStartTone", p.getUseAudioSegmentStartTone());
        map.put("useAudioSegmentDropTone",  p.getUseAudioSegmentDropTone());
        return map;
    }

    private Map<String, Object> getTalkgroupsPreferences()
    {
        TalkgroupFormatPreference p = mUserPreferences.getTalkgroupFormatPreference();
        Map<String, Object> map = new LinkedHashMap<>();
        for(Protocol protocol : Protocol.TALKGROUP_PROTOCOLS)
        {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("format",           p.getTalkgroupFormat(protocol).name());
            entry.put("fixedWidth",        p.isTalkgroupFixedWidth(protocol));
            entry.put("availableFormats",  TalkgroupFormatPreference.getFormats(protocol).stream()
                    .map(Enum::name).toList());
            map.put(protocol.name(), entry);
        }
        return map;
    }

    // ── New category writers ──────────────────────────────────────────────────

    private void applyDisplayUpdates(Map<String, Object> updates)
    {
        DecodeEventPreference p = mUserPreferences.getDecodeEventPreference();
        applyString(updates, "timestampFormat", v -> p.setTimestampFormat(parseEnum(TimestampFormat.class, v, "timestampFormat")));
    }

    private void applyCallsUpdates(Map<String, Object> updates)
    {
        CallManagementPreference p = mUserPreferences.getCallManagementPreference();
        applyBoolean(updates, "duplicateCallDetectionByTalkgroupEnabled", p::setDuplicateCallDetectionByTalkgroupEnabled);
        applyBoolean(updates, "duplicateCallDetectionByRadioEnabled",     p::setDuplicateCallDetectionByRadioEnabled);
        applyBoolean(updates, "duplicatePlaybackSuppressionEnabled",      p::setDuplicatePlaybackSuppressionEnabled);
        applyBoolean(updates, "duplicateRecordingSuppressionEnabled",     p::setDuplicateRecordingSuppressionEnabled);
        applyBoolean(updates, "duplicateStreamingSuppressionEnabled",     p::setDuplicateStreamingSuppressionEnabled);
    }

    private void applyRecordingUpdates(Map<String, Object> updates)
    {
        RecordPreference p = mUserPreferences.getRecordPreference();
        applyString(updates, "audioRecordFormat", v -> p.setAudioRecordFormat(parseEnum(RecordFormat.class, v, "audioRecordFormat")));
    }

    private void applyMp3Updates(Map<String, Object> updates)
    {
        MP3Preference p = mUserPreferences.getMP3Preference();
        applyString(updates, "mp3Setting",      v -> p.setMP3Setting(parseEnum(MP3Setting.class, v, "mp3Setting")));
        applyString(updates, "audioSampleRate", v -> p.setAudioSampleRate(parseEnum(InputAudioFormat.class, v, "audioSampleRate")));
    }

    private void applyTunersUpdates(Map<String, Object> updates)
    {
        TunerPreference p = mUserPreferences.getTunerPreference();
        applyString(updates, "channelizerType",    v -> p.setChannelizerType(parseEnum(ChannelizerType.class, v, "channelizerType")));
        applyString(updates, "rspDuoSelectionMode", v -> p.setRspDuoTunerMode(parseEnum(RspDuoSelectionMode.class, v, "rspDuoSelectionMode")));
    }

    private void applyAudioUpdates(Map<String, Object> updates)
    {
        PlaybackPreference p = mUserPreferences.getPlaybackPreference();
        applyBoolean(updates, "useAudioSegmentStartTone", p::setUseAudioSegmentStartTone);
        applyBoolean(updates, "useAudioSegmentDropTone",  p::setUseAudioSegmentDropTone);
    }

    private void applyTalkgroupsUpdates(Map<String, Object> updates)
    {
        TalkgroupFormatPreference p = mUserPreferences.getTalkgroupFormatPreference();
        Set<String> validKeys = Protocol.TALKGROUP_PROTOCOLS.stream()
                .map(Protocol::name)
                .collect(Collectors.toSet());
        Set<String> unknownKeys = updates.keySet().stream()
                .filter(key -> !validKeys.contains(key))
                .collect(Collectors.toSet());

        if(!unknownKeys.isEmpty())
        {
            mLog.warn("Ignoring unknown talkgroup preference keys: {}", unknownKeys);
        }

        for(Protocol protocol : Protocol.TALKGROUP_PROTOCOLS)
        {
            Object entry = updates.get(protocol.name());
            if(!(entry instanceof Map<?, ?> m))
            {
                continue;
            }
            Object fmt = m.get("format");
            if(fmt instanceof String fmtStr)
            {
                p.setTalkgroupFormat(protocol,
                        parseEnum(IntegerFormat.class, fmtStr, "format"));
            }
            else if(fmt != null)
            {
                throw new IllegalArgumentException("expected string for format, got: " +
                        fmt.getClass().getSimpleName());
            }
            Object fw = m.get("fixedWidth");
            if(fw instanceof Boolean fixedWidth)
            {
                p.setTalkgroupFixedWidth(protocol, fixedWidth);
            }
            else if(fw != null)
            {
                throw new IllegalArgumentException("Invalid fixedWidth value for protocol " + protocol.name() +
                        ": expected boolean, got: " + fw.getClass().getSimpleName());
            }
        }
    }

    /** Parses an enum from a string value (case-insensitive), throwing a descriptive {@link IllegalArgumentException} on failure. */
    private static <E extends Enum<E>> E parseEnum(Class<E> type, String value, String fieldName)
    {
        String normalized = value == null ? null : value.trim().toUpperCase(java.util.Locale.ROOT);

        if(normalized == null || normalized.isEmpty())
        {
            throw new IllegalArgumentException("Invalid value for " + fieldName + ": " + value);
        }

        try
        {
            return Enum.valueOf(type, normalized);
        }
        catch(IllegalArgumentException e)
        {
            throw new IllegalArgumentException("Invalid value for " + fieldName + ": " + value, e);
        }
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private interface BooleanConsumer
    {
        void accept(boolean b);
    }

    private void applyString(Map<String, Object> updates, String key, Consumer<String> consumer)
    {
        if(updates.containsKey(key))
        {
            Object val = updates.get(key);
            if(val == null)
            {
                throw new IllegalArgumentException("Field '" + key + "' cannot be null");
            }
            if(!(val instanceof String))
            {
                throw new IllegalArgumentException("Expected string for '" + key + "' but got: " + val.getClass().getSimpleName());
            }
            consumer.accept((String) val);
        }
    }

    private void applyInt(Map<String, Object> updates, String key, IntConsumer consumer)
    {
        if(updates.containsKey(key))
        {
            Object val = updates.get(key);
            if(val == null)
            {
                throw new IllegalArgumentException("Expected integer for '" + key + "' but got null");
            }

            if(val instanceof Number n)
            {
                if(!isIntegralNumber(n))
                {
                    throw new IllegalArgumentException("Expected integer value for '" + key + "' but got: " + val);
                }

                long longValue = n.longValue();
                if(longValue < Integer.MIN_VALUE || longValue > Integer.MAX_VALUE)
                {
                    throw new IllegalArgumentException("Value for '" + key + "' is out of integer range: " + val);
                }
                consumer.accept((int)longValue);
            }
            else
            {
                throw new IllegalArgumentException("Expected integer for '" + key + "' but got: " + val);
            }
        }
    }

    private static boolean isIntegralNumber(Number number)
    {
        if(number instanceof Byte || number instanceof Short || number instanceof Integer
                || number instanceof Long || number instanceof BigInteger)
        {
            return true;
        }

        if(number instanceof BigDecimal bigDecimal)
        {
            return bigDecimal.stripTrailingZeros().scale() <= 0;
        }

        double value = number.doubleValue();
        return Double.isFinite(value) && value == Math.rint(value);
    }

    private void applyBoolean(Map<String, Object> updates, String key, BooleanConsumer consumer)
    {
        if(updates.containsKey(key))
        {
            Object val = updates.get(key);
            if(val == null)
            {
                throw new IllegalArgumentException("Expected boolean for '" + key + "' but got null");
            }

            if(val instanceof Boolean b)
            {
                consumer.accept(b);
            }
            else
            {
                throw new IllegalArgumentException("Expected boolean for '" + key + "' but got: "
                        + val + " (" + val.getClass().getSimpleName() + ")");
            }
        }
    }
}
