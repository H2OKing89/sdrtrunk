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
 * *****************************************************************************
 */

package io.github.dsheirer.util;

import java.util.Locale;
import java.util.regex.Pattern;
import java.util.UUID;
import org.slf4j.Logger;

/**
 * Utility methods for validating and normalizing stable UUID identity fields.
 */
public final class UuidValidationUtils
{
    private static final Pattern UPPER_TO_UPPER_LOWER = Pattern.compile("([A-Z]+)([A-Z][a-z])");
    private static final Pattern LOWER_TO_UPPER = Pattern.compile("([a-z0-9])([A-Z])");
    private static final Pattern MULTI_WHITESPACE = Pattern.compile("\\s+");

    private UuidValidationUtils()
    {
    }

    /**
     * Validates a UUID string and returns the value to persist.
     * <p>
     * Behavior:
     * <ul>
     *   <li>If {@code uuid} is {@code null}, returns {@code null} (clear value).</li>
     *   <li>If {@code uuid} parses as UUID, returns canonical lower-case UUID text.</li>
     *   <li>If {@code uuid} is invalid and no existing value is present, generates and returns a random UUID.</li>
     *   <li>If {@code uuid} is invalid and an existing value is present, keeps and returns the existing value.</li>
     * </ul>
     */
    public static String validateAndSetUuid(String uuid, String existingUuid, Logger logger, String entityLabel)
    {
        if(uuid == null)
        {
            return null;
        }

        // Blank string is treated identically to null: clear the stored value.
        if(uuid.isBlank())
        {
            return null;
        }

        try
        {
            return UUID.fromString(uuid).toString();
        }
        catch(IllegalArgumentException e)
        {
            String logEntityLabel = toLogEntityLabel(entityLabel);

            if(existingUuid == null || existingUuid.isBlank())
            {
                String generatedUuid = UUID.randomUUID().toString();
                logger.warn("Invalid {} UUID '{}' — no existing UUID, generated new '{}'.",
                        logEntityLabel, uuid, generatedUuid);
                return generatedUuid;
            }

            try
            {
                return UUID.fromString(existingUuid).toString();
            }
            catch(IllegalArgumentException ignored)
            {
                String generatedUuid = UUID.randomUUID().toString();
                logger.warn("Invalid {} UUID '{}' — existing UUID '{}' also invalid, generated new '{}'.",
                        logEntityLabel, uuid, existingUuid, generatedUuid);
                return generatedUuid;
            }
        }
    }

    private static String toLogEntityLabel(String entityLabel)
    {
        if(entityLabel == null || entityLabel.isBlank())
        {
            return "entity";
        }

        String normalized = entityLabel.trim()
            .replace('_', ' ')
            .replace('-', ' ');

        normalized = UPPER_TO_UPPER_LOWER.matcher(normalized).replaceAll("$1 $2");
        normalized = LOWER_TO_UPPER.matcher(normalized).replaceAll("$1 $2");
        normalized = MULTI_WHITESPACE.matcher(normalized).replaceAll(" ").trim();

        return normalized.isEmpty() ? "entity" : normalized.toLowerCase(Locale.ROOT);
    }
}