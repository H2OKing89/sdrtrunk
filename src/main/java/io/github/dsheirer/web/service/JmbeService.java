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
import io.github.dsheirer.preference.decoder.JmbeLibraryPreference;
import io.github.dsheirer.web.dto.JmbeStatusDTO;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Service facade for JMBE library status and path configuration.
 */
public class JmbeService
{
    private static final Logger mLog = LoggerFactory.getLogger(JmbeService.class);
    private final UserPreferences mUserPreferences;

    public JmbeService(UserPreferences userPreferences)
    {
        mUserPreferences = Objects.requireNonNull(userPreferences, "userPreferences must not be null");
    }

    /** Returns current JMBE installation status. */
    public JmbeStatusDTO getStatus()
    {
        JmbeLibraryPreference prefs = mUserPreferences.getJmbeLibraryPreference();
        Path path = prefs.getPathJmbeLibrary();
        boolean installed = path != null && Files.exists(path);
        String pathStr = path != null ? path.toAbsolutePath().toString() : null;
        return new JmbeStatusDTO(installed, pathStr);
    }

    /**
     * Sets the JMBE library path.
     *
     * @param path absolute path string to the JMBE jar
     * @throws IllegalArgumentException if the file does not exist
     */
    public JmbeStatusDTO setLibraryPath(String path)
    {
        if(path == null || path.isBlank())
        {
            throw new IllegalArgumentException("path must not be blank");
        }
        Path jmbePath;
        try
        {
            jmbePath = Paths.get(path);
        }
        catch(InvalidPathException e)
        {
            throw new IllegalArgumentException("Invalid path: " + path, e);
        }
        if(!Files.exists(jmbePath))
        {
            throw new IllegalArgumentException("JMBE file not found: " + path);
        }
        mUserPreferences.getJmbeLibraryPreference().setPathJmbeLibrary(jmbePath);
        mLog.info("JMBE library path updated to '{}'", jmbePath);
        return getStatus();
    }
}
