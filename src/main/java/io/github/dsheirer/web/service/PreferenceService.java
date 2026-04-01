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

import io.github.dsheirer.preference.UserPreferences;
import io.github.dsheirer.preference.directory.DirectoryPreference;
import io.github.dsheirer.preference.web.WebServerPreference;
import java.nio.file.InvalidPathException;
import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Service facade that exposes selected user preferences as key-value maps
 * for {@code GET /api/v1/preferences/{category}} and
 * {@code PUT /api/v1/preferences/{category}}.
 *
 * <p>Supported categories: {@code directories}, {@code web}, {@code application}.
 */
public class PreferenceService
{
    private static final Logger mLog = LoggerFactory.getLogger(PreferenceService.class);

    private static final Set<String> SUPPORTED_CATEGORIES = Set.of(
            "directories", "web", "application"
    );

    private final UserPreferences mUserPreferences;

    public PreferenceService(UserPreferences userPreferences)
    {
        mUserPreferences = userPreferences;
    }

    /** Returns the names of all supported preference categories. */
    public Set<String> getCategories()
    {
        return SUPPORTED_CATEGORIES;
    }

    /**
     * Returns a key-value snapshot of the specified preference category.
     *
     * @throws NoSuchElementException if the category is not supported
     */
    public Map<String, Object> getPreferences(String category)
    {
        return switch(category.toLowerCase())
        {
            case "directories" -> getDirectoriesPreferences();
            case "web"         -> getWebPreferences();
            case "application" -> getApplicationPreferences();
            default -> throw new NoSuchElementException("Unknown preference category: " + category);
        };
    }

    /**
     * Applies a key-value map of updates to the specified preference category.
     *
     * @throws NoSuchElementException if the category is not supported
     * @return the updated preference snapshot
     */
    public Map<String, Object> updatePreferences(String category, Map<String, Object> updates)
    {
        switch(category.toLowerCase())
        {
            case "directories" -> applyDirectoriesUpdates(updates);
            case "web"         -> applyWebUpdates(updates);
            case "application" -> applyApplicationUpdates(updates);
            default -> throw new NoSuchElementException("Unknown preference category: " + category);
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
        applyString(updates, "applicationLogs",
                v -> {
                    try { dirs.setDirectoryApplicationLogs(Paths.get(v)); }
                    catch(InvalidPathException | NullPointerException e) { throw new IllegalArgumentException("Invalid path for applicationLogs: " + v, e); }
                });
        applyString(updates, "recordings",
                v -> {
                    try { dirs.setDirectoryRecording(Paths.get(v)); }
                    catch(InvalidPathException | NullPointerException e) { throw new IllegalArgumentException("Invalid path for recordings: " + v, e); }
                });
        applyString(updates, "eventLogs",
                v -> {
                    try { dirs.setDirectoryEventLogs(Paths.get(v)); }
                    catch(InvalidPathException | NullPointerException e) { throw new IllegalArgumentException("Invalid path for eventLogs: " + v, e); }
                });
        applyString(updates, "screenCaptures",
                v -> {
                    try { dirs.setDirectoryScreenCapture(Paths.get(v)); }
                    catch(InvalidPathException | NullPointerException e) { throw new IllegalArgumentException("Invalid path for screenCaptures: " + v, e); }
                });
        applyString(updates, "playlists",
                v -> {
                    try { dirs.setDirectoryPlaylist(Paths.get(v)); }
                    catch(InvalidPathException | NullPointerException e) { throw new IllegalArgumentException("Invalid path for playlists: " + v, e); }
                });
        applyString(updates, "streaming",
                v -> {
                    try { dirs.setDirectoryStreaming(Paths.get(v)); }
                    catch(InvalidPathException | NullPointerException e) { throw new IllegalArgumentException("Invalid path for streaming: " + v, e); }
                });
    }

    private void applyWebUpdates(Map<String, Object> updates)
    {
        WebServerPreference web = mUserPreferences.getWebServerPreference();
        applyBoolean(updates, "enabled", web::setEnabled);
        applyInt(updates, "port", v -> {
            if(v < 1 || v > 65535)
            {
                throw new IllegalArgumentException("port must be 1–65535");
            }
            web.setPort(v);
        });
        applyString(updates, "bindAddress", web::setBindAddress);
        applyBoolean(updates, "authEnabled", web::setAuthEnabled);
        applyString(updates, "username", web::setUsername);
        applyBoolean(updates, "httpsEnabled", web::setHttpsEnabled);
        applyString(updates, "keystorePath", web::setKeystorePath);
        applyInt(updates, "mutationRateLimitRps", v -> {
            if(v <= 0)
            {
                throw new IllegalArgumentException("mutationRateLimitRps must be > 0");
            }
            web.setMutationRateLimitRps(v);
        });
        applyInt(updates, "eventBatchMs", v -> {
            if(v <= 0)
            {
                throw new IllegalArgumentException("eventBatchMs must be > 0");
            }
            web.setEventBatchMs(v);
        });
    }

    private void applyApplicationUpdates(Map<String, Object> updates)
    {
        applyInt(updates, "channelAutoStartTimeout",
                mUserPreferences.getApplicationPreference()::setChannelAutoStartTimeout);
        applyBoolean(updates, "automaticDiagnosticMonitoring",
                mUserPreferences.getApplicationPreference()::setAutomaticDiagnosticMonitoring);
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private interface StringConsumer
    {
        void accept(String s);
    }

    private interface IntConsumer
    {
        void accept(int i);
    }

    private interface BooleanConsumer
    {
        void accept(boolean b);
    }

    private void applyString(Map<String, Object> updates, String key, StringConsumer consumer)
    {
        if(updates.containsKey(key))
        {
            Object val = updates.get(key);
            if(val != null && !(val instanceof String))
            {
                throw new IllegalArgumentException("Expected string for '" + key + "' but got: " + val.getClass().getSimpleName());
            }
            consumer.accept(val != null ? (String) val : null);
        }
    }

    private void applyInt(Map<String, Object> updates, String key, IntConsumer consumer)
    {
        if(updates.containsKey(key))
        {
            Object val = updates.get(key);
            if(val instanceof Number n)
            {
                consumer.accept(n.intValue());
            }
            else
            {
                throw new IllegalArgumentException("Expected integer for '" + key + "' but got: " + val);
            }
        }
    }

    private void applyBoolean(Map<String, Object> updates, String key, BooleanConsumer consumer)
    {
        if(updates.containsKey(key))
        {
            Object val = updates.get(key);
            if(val instanceof Boolean b)
            {
                consumer.accept(b);
            }
            else
            {
                throw new IllegalArgumentException("Expected boolean for '" + key + "' but got: " + val);
            }
        }
    }
}
