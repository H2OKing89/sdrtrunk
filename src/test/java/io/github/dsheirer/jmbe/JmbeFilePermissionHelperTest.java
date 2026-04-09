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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JmbeFilePermissionHelperTest
{
    @TempDir
    Path mTempDir;

    @Test
    void restoreExecutablePermissions_marksRequiredFilesExecutable() throws IOException
    {
        Path binDir = Files.createDirectories(mTempDir.resolve("creator-linux-x86_64-v1.0.9/bin"));
        Path libDir = Files.createDirectories(mTempDir.resolve("creator-linux-x86_64-v1.0.9/lib"));

        Path creator = Files.writeString(binDir.resolve("creator"), "#!/usr/bin/env sh\n");
        Path javaBinary = Files.writeString(binDir.resolve("java"), "binary\n");
        Path jspawnhelper = Files.writeString(libDir.resolve("jspawnhelper"), "helper\n");
        Path jarFile = Files.writeString(libDir.resolve("creator-1.0.9.jar"), "jar\n");

        Set<PosixFilePermission> permissions = Set.of(PosixFilePermission.OWNER_READ,
                PosixFilePermission.OWNER_WRITE);
        Files.setPosixFilePermissions(creator, permissions);
        Files.setPosixFilePermissions(javaBinary, permissions);
        Files.setPosixFilePermissions(jspawnhelper, permissions);
        Files.setPosixFilePermissions(jarFile, permissions);

        JmbeFilePermissionHelper.restoreExecutablePermissions(mTempDir, OSType.LINUX_X86_64);

        assertTrue(Files.isExecutable(creator));
        assertTrue(Files.isExecutable(javaBinary));
        assertTrue(Files.isExecutable(jspawnhelper));
        assertFalse(Files.isExecutable(jarFile));
    }
}