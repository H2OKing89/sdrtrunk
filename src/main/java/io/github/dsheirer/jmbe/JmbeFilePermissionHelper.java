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

package io.github.dsheirer.jmbe;

import io.github.dsheirer.util.OSType;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Restores executable permissions on extracted JMBE creator files for POSIX systems.
 */
final class JmbeFilePermissionHelper
{
    private JmbeFilePermissionHelper()
    {
    }

    static void restoreExecutablePermissions(Path root, OSType osType) throws IOException
    {
        if(root == null || osType == null || (!osType.isLinux() && !osType.isOsx()))
        {
            return;
        }

        try(Stream<Path> pathStream = Files.walk(root))
        {
            pathStream.filter(Files::isRegularFile)
                    .filter(JmbeFilePermissionHelper::shouldBeExecutable)
                    .forEach(JmbeFilePermissionHelper::makeOwnerExecutable);
        }
    }

    private static boolean shouldBeExecutable(Path path)
    {
        Path fileName = path.getFileName();
        if(fileName == null)
        {
            return false;
        }

        String name = fileName.toString();
        if("jexec".equals(name) || "jspawnhelper".equals(name))
        {
            return true;
        }

        Path parent = path.getParent();
        return parent != null && parent.getFileName() != null && "bin".equals(parent.getFileName().toString());
    }

    private static void makeOwnerExecutable(Path path)
    {
        try
        {
            Set<PosixFilePermission> permissions = Files.getPosixFilePermissions(path);
            if(permissions.add(PosixFilePermission.OWNER_EXECUTE))
            {
                Files.setPosixFilePermissions(path, permissions);
            }
        }
        catch(IOException e)
        {
            throw new IllegalStateException("Unable to restore executable permissions for: " + path, e);
        }
        catch(UnsupportedOperationException e)
        {
            if(!path.toFile().setExecutable(true, true) && !Files.isExecutable(path))
            {
                throw new IllegalStateException("Unable to restore executable permissions for: " + path, e);
            }
        }
    }
}