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

import com.google.gson.JsonObject;
import io.github.dsheirer.jmbe.github.Release;
import io.github.dsheirer.jmbe.github.Version;
import io.github.dsheirer.preference.UserPreferences;
import io.github.dsheirer.preference.decoder.JmbeLibraryPreference;
import io.github.dsheirer.preference.directory.DirectoryPreference;
import io.github.dsheirer.web.dto.JmbeStatusDTO;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JmbeServiceTest
{
    @Test
    @SuppressWarnings("null")
    void startDownload_exposesBuildErrorFromFailedProgressAndClearsItOnSuccess()
    {
        UserPreferences userPreferences = mock(UserPreferences.class);
        JmbeLibraryPreference jmbePreference = mock(JmbeLibraryPreference.class);
        DirectoryPreference directoryPreference = mock(DirectoryPreference.class);
        SimpMessagingTemplate messaging = mock(SimpMessagingTemplate.class);

        when(userPreferences.getJmbeLibraryPreference()).thenReturn(jmbePreference);
        when(userPreferences.getDirectoryPreference()).thenReturn(directoryPreference);
        when(directoryPreference.getDirectoryJmbe()).thenReturn(Path.of("/tmp"));
        when(jmbePreference.getPathJmbeLibrary()).thenReturn(null);

        Release release = new Release(new Version(1, 2, 3, null), new JsonObject());
        Deque<java.util.function.Function<TestBuildCallbacks, Runnable>> taskFactories = new ArrayDeque<>();
        taskFactories.add(callbacks -> () -> callbacks.progress().accept("Failed: network unavailable"));
        taskFactories.add(callbacks -> () -> {
            callbacks.progress().accept("Downloading: asset.zip");
            callbacks.onSuccess().run();
        });

        TestJmbeService service = new TestJmbeService(userPreferences, messaging, release, taskFactories);

        service.startDownload();

        JmbeStatusDTO failed = service.getStatus();
        assertFalse(failed.isBuilding());
        assertEquals("Failed: network unavailable", failed.getBuildError());
        assertTrue(failed.getBuildLog().contains("Failed: network unavailable"));

        service.startDownload();

        JmbeStatusDTO succeeded = service.getStatus();
        assertFalse(succeeded.isBuilding());
        assertNull(succeeded.getBuildError());
        assertEquals(100, succeeded.getBuildProgress());
        verify(messaging, atLeastOnce()).convertAndSend(eq("/topic/jmbe/status"), any(Object.class));
    }

    @Test
    @SuppressWarnings("null")
    void startDownload_doesNotAppendLiteralNullForNullProgressLines()
    {
        UserPreferences userPreferences = mock(UserPreferences.class);
        JmbeLibraryPreference jmbePreference = mock(JmbeLibraryPreference.class);
        DirectoryPreference directoryPreference = mock(DirectoryPreference.class);
        SimpMessagingTemplate messaging = mock(SimpMessagingTemplate.class);

        when(userPreferences.getJmbeLibraryPreference()).thenReturn(jmbePreference);
        when(userPreferences.getDirectoryPreference()).thenReturn(directoryPreference);
        when(directoryPreference.getDirectoryJmbe()).thenReturn(Path.of("/tmp"));
        when(jmbePreference.getPathJmbeLibrary()).thenReturn(null);

        Release release = new Release(new Version(1, 2, 3, null), new JsonObject());
        Deque<java.util.function.Function<TestBuildCallbacks, Runnable>> taskFactories = new ArrayDeque<>();
        taskFactories.add(callbacks -> () -> {
            callbacks.progress().accept(null);
            callbacks.progress().accept("Downloading: asset.zip");
            callbacks.onSuccess().run();
        });

        TestJmbeService service = new TestJmbeService(userPreferences, messaging, release, taskFactories);

        service.startDownload();

        JmbeStatusDTO status = service.getStatus();
        assertNotNull(status.getBuildLog());
        assertFalse(status.getBuildLog().contains("null"));
        assertEquals(100, status.getBuildProgress());
    }

    private record TestBuildCallbacks(Consumer<String> progress, Runnable onSuccess) {}

    private static class TestJmbeService extends JmbeService
    {
        private final Release mRelease;
        private final Deque<java.util.function.Function<TestBuildCallbacks, Runnable>> mTaskFactories;

        private TestJmbeService(UserPreferences userPreferences, SimpMessagingTemplate messaging, Release release,
                                Deque<java.util.function.Function<TestBuildCallbacks, Runnable>> taskFactories)
        {
            super(userPreferences, messaging);
            mRelease = release;
            mTaskFactories = taskFactories;
        }

        @Override
        public Release getLatestRelease()
        {
            return mRelease;
        }

        @Override
        protected Runnable createBuildTask(Release release, Path libraryPath, Consumer<String> progressCallback,
                                           Runnable onSuccess)
        {
            return mTaskFactories.removeFirst().apply(new TestBuildCallbacks(progressCallback, onSuccess));
        }

        @Override
        protected void executeBuildTask(Runnable task)
        {
            task.run();
        }
    }
}