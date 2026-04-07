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

package io.github.dsheirer.web.bridge;

import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.IThrowableProxy;
import ch.qos.logback.classic.spi.StackTraceElementProxy;
import ch.qos.logback.core.AppenderBase;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

/**
 * In-memory circular log buffer that stores the last {@value #CAPACITY} log lines.
 * <p>
 * Registered programmatically with the root logback logger when the web server starts.
 * Access recent log lines via {@link #getLines(int, String)}.
 */
public class WebLogBuffer extends AppenderBase<ILoggingEvent>
{
    private static final int CAPACITY = 2000;
    private static final DateTimeFormatter FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS").withZone(ZoneId.systemDefault());

    private final Deque<String> mBuffer = new ArrayDeque<>(CAPACITY);

    @Override
    protected void append(ILoggingEvent event)
    {
        StringBuilder sb = new StringBuilder(
                FORMATTER.format(Instant.ofEpochMilli(event.getTimeStamp())))
                .append(" [").append(event.getLevel()).append("] ")
                .append(event.getLoggerName())
                .append(" - ")
                .append(event.getFormattedMessage());

        IThrowableProxy tp = event.getThrowableProxy();
        if(tp != null)
        {
            final int maxDepth = 10;
            int depth = 0;

            for(IThrowableProxy current = tp; current != null; current = current.getCause())
            {
                if(depth >= maxDepth)
                {
                    sb.append(System.lineSeparator())
                      .append("\t...")
                      .append(" throwable cause chain truncated at depth ")
                      .append(maxDepth);
                    break;
                }

                sb.append(System.lineSeparator())
                  .append(current.getClassName()).append(": ").append(current.getMessage());
                StackTraceElementProxy[] steps = current.getStackTraceElementProxyArray();
                if(steps != null)
                {
                    for(StackTraceElementProxy step : steps)
                    {
                        sb.append(System.lineSeparator()).append("\t").append(step);
                    }
                }

                depth++;
            }
        }

        String line = sb.toString();
        synchronized(mBuffer)
        {
            if(mBuffer.size() >= CAPACITY)
            {
                mBuffer.pollFirst();
            }
            mBuffer.addLast(line);
        }
    }

    /**
     * Returns the last {@code count} log lines that contain {@code filter} (case-insensitive).
     * If {@code filter} is null or empty, all lines up to {@code count} are returned.
     *
     * @param count  maximum number of lines to return
     * @param filter optional substring filter
     * @return matching log lines, oldest first
     */
    public List<String> getLines(int count, String filter)
    {
        String lowerFilter = (filter != null && !filter.isBlank()) ? filter.toLowerCase(Locale.ROOT) : null;
        List<String> snapshot;
        int maxCount;

        synchronized(mBuffer)
        {
            snapshot = new ArrayList<>(mBuffer);
            maxCount = Math.max(0, Math.min(count, snapshot.size()));
        }

        if(lowerFilter == null)
        {
            int start = Math.max(0, snapshot.size() - maxCount);
            return new ArrayList<>(snapshot.subList(start, snapshot.size()));
        }

        List<String> result = new ArrayList<>(maxCount);

        for(int index = snapshot.size() - 1; index >= 0 && result.size() < maxCount; index--)
        {
            String line = snapshot.get(index);
            String lineLower = line.toLowerCase(Locale.ROOT);
            if(lowerFilter == null || lineLower.contains(lowerFilter))
            {
                result.add(line);
            }
        }

        Collections.reverse(result);
        return result;
    }
}
