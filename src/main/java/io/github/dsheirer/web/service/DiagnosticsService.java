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

import io.github.dsheirer.controller.channel.ChannelProcessingManager;
import io.github.dsheirer.monitor.DiagnosticMonitor;
import io.github.dsheirer.preference.UserPreferences;
import io.github.dsheirer.source.tuner.manager.TunerManager;
import io.github.dsheirer.web.bridge.WebLogBuffer;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/**
 * Service facade for diagnostic report generation and in-memory log access.
 */
public class DiagnosticsService
{
    private static final int MIN_LOG_LINES = 1;
    private static final int MAX_LOG_LINES = 2000;
    private static final int MAX_FILTER_LENGTH = 256;

    private final DiagnosticMonitor mDiagnosticMonitor;
    private final WebLogBuffer mLogBuffer;

    /**
     * Creates a headless {@link DiagnosticMonitor} (does not call {@code start()}).
     */
    public DiagnosticsService(UserPreferences userPreferences,
                              ChannelProcessingManager channelProcessingManager,
                              TunerManager tunerManager,
                              WebLogBuffer logBuffer)
    {
        Objects.requireNonNull(userPreferences, "userPreferences must not be null");
        Objects.requireNonNull(channelProcessingManager, "channelProcessingManager must not be null");
        Objects.requireNonNull(tunerManager, "tunerManager must not be null");
        mLogBuffer = Objects.requireNonNull(logBuffer, "logBuffer must not be null");
        mDiagnosticMonitor = new DiagnosticMonitor(userPreferences, channelProcessingManager, tunerManager, true);
    }

    /**
     * Generates a processing-state diagnostic report and returns the written file path.
     *
     * @throws IOException if the report file cannot be written
     */
    public Path generateProcessingReport() throws IOException
    {
        return mDiagnosticMonitor.generateProcessingDiagnosticReport("Web-initiated diagnostic report");
    }

    /**
     * Generates a thread-dump report and returns the written file path.
     *
     * @throws IOException if the report file cannot be written
     */
    public Path generateThreadDumpReport() throws IOException
    {
        return mDiagnosticMonitor.generateThreadDumpReport();
    }

    /**
     * Returns the most recent log lines from the in-memory ring buffer.
     *
     * @param count  maximum number of lines to return (clamped to 1–2000)
     * @param filter optional substring filter (null/empty = no filter)
     * @return log lines, oldest first
     */
    public List<String> getLogLines(int count, String filter)
    {
        int clamped = Math.max(MIN_LOG_LINES, Math.min(count, MAX_LOG_LINES));
        return mLogBuffer.getLines(clamped, normalizeFilter(filter));
    }

    private static String normalizeFilter(String filter)
    {
        if(filter == null)
        {
            return null;
        }

        String trimmed = filter.trim();
        if(trimmed.isEmpty())
        {
            return null;
        }

        return trimmed.length() > MAX_FILTER_LENGTH
                ? trimmed.substring(0, MAX_FILTER_LENGTH)
                : trimmed;
    }
}
