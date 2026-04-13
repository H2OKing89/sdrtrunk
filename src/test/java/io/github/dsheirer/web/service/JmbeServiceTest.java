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
import io.github.dsheirer.jmbe.JmbeDownloadTask;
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
import org.junit.jupiter.api.BeforeEach;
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
    private UserPreferences mUserPreferences;
    private JmbeLibraryPreference mJmbePreference;
    private DirectoryPreference mDirectoryPreference;
    private SimpMessagingTemplate mMessaging;

    @BeforeEach
    @SuppressWarnings("null")
    void setUp()
    {
        mUserPreferences = mock(UserPreferences.class);
        mJmbePreference = mock(JmbeLibraryPreference.class);
        mDirectoryPreference = mock(DirectoryPreference.class);
        mMessaging = mock(SimpMessagingTemplate.class);

        when(mUserPreferences.getJmbeLibraryPreference()).thenReturn(mJmbePreference);
        when(mUserPreferences.getDirectoryPreference()).thenReturn(mDirectoryPreference);
        when(mDirectoryPreference.getDirectoryJmbe()).thenReturn(Path.of("/tmp"));
        when(mJmbePreference.getPathJmbeLibrary()).thenReturn(null);
    }

    @Test
    @SuppressWarnings("null")
    void getStatus_includesCurrentVersion()
    {
        when(mJmbePreference.getCurrentVersion()).thenReturn(new Version(1, 2, 3, null));

        JmbeService service = new JmbeService(mUserPreferences, mMessaging);

        JmbeStatusDTO status = service.getStatus();

        assertEquals("1.2.3", status.getVersion());
    }

    @Test
    @SuppressWarnings("null")
    void setLibraryPath_blankPath_resetsConfiguredLibrary()
    {
        JmbeService service = new JmbeService(mUserPreferences, mMessaging);

        service.setLibraryPath("   ");

        verify(mJmbePreference).resetPathJmbeLibrary();
    }

    @Test
    @SuppressWarnings("null")
    void startDownload_exposesBuildErrorFromFailedProgressAndClearsItOnSuccess()
    {
        Release release = new Release(new Version(1, 2, 3, null), new JsonObject());
        Deque<java.util.function.Function<TestBuildCallbacks, Runnable>> taskFactories = new ArrayDeque<>();
        taskFactories.add(callbacks -> () -> callbacks.progress().accept("Failed: network unavailable"));
        taskFactories.add(callbacks -> () -> {
            callbacks.progress().accept("Downloading: asset.zip");
            callbacks.onSuccess().run();
        });

        TestJmbeService service = new TestJmbeService(mUserPreferences, mMessaging, release, taskFactories);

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
        verify(mMessaging, atLeastOnce()).convertAndSend(eq("/topic/jmbe/status"), any(JmbeStatusDTO.class));
    }

    @Test
    @SuppressWarnings("null")
    void startDownload_doesNotAppendLiteralNullForNullProgressLines()
    {
        Release release = new Release(new Version(1, 2, 3, null), new JsonObject());
        Deque<java.util.function.Function<TestBuildCallbacks, Runnable>> taskFactories = new ArrayDeque<>();
        taskFactories.add(callbacks -> () -> {
            callbacks.progress().accept(null);
            callbacks.progress().accept("Downloading: asset.zip");
            callbacks.onSuccess().run();
        });

        TestJmbeService service = new TestJmbeService(mUserPreferences, mMessaging, release, taskFactories);

        service.startDownload();

        JmbeStatusDTO status = service.getStatus();
        assertNotNull(status.getBuildLog());
        assertFalse(status.getBuildLog().contains("null"));
        assertEquals(100, status.getBuildProgress());
    }

    @Test
    @SuppressWarnings("null")
    void startDownload_withNullReleaseVersion_usesUnknownJarName()
    {
        Release release = new Release(null, new JsonObject());
        Deque<java.util.function.Function<TestBuildCallbacks, Runnable>> taskFactories = new ArrayDeque<>();
        taskFactories.add(callbacks -> () -> callbacks.onSuccess().run());

        TestJmbeService service = new TestJmbeService(mUserPreferences, mMessaging, release, taskFactories);

        service.startDownload();

        assertEquals("unknown.jar", service.getLastLibraryPath().getFileName().toString());
    }

    @Test
    @SuppressWarnings("null")
    void computeProgress_returnsExpectedProgressForEachStatusConstant()
    {
        assertEquals(95, JmbeService.computeProgress(JmbeDownloadTask.STATUS_SUCCESS + " /tmp/jmbe.jar"));
        assertEquals(60, JmbeService.computeProgress(JmbeDownloadTask.STATUS_EXTRACTED + " /tmp/archive"));
        assertEquals(40, JmbeService.computeProgress(JmbeDownloadTask.STATUS_DOWNLOADED + " asset.zip"));
        assertEquals(10, JmbeService.computeProgress(JmbeDownloadTask.STATUS_DOWNLOADING + " asset.zip"));
        assertEquals(5, JmbeService.computeProgress("some unrecognised progress text"));
    }

    @Test
    @SuppressWarnings("null")
    void computeProgress_isCaseInsensitive()
    {
        assertEquals(95, JmbeService.computeProgress(JmbeDownloadTask.STATUS_SUCCESS.toUpperCase()));
        assertEquals(10, JmbeService.computeProgress(JmbeDownloadTask.STATUS_DOWNLOADING.toLowerCase()));
    }

    private record TestBuildCallbacks(Consumer<String> progress, Runnable onSuccess) {}

    private static class TestJmbeService extends JmbeService
    {
        private final Release mRelease;
        private final Deque<java.util.function.Function<TestBuildCallbacks, Runnable>> mTaskFactories;
        private Path mLastLibraryPath;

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
            mLastLibraryPath = libraryPath;

            if(mTaskFactories.isEmpty())
            {
                throw new IllegalStateException("No task factory configured for createBuildTask()");
            }

            return mTaskFactories.removeFirst().apply(new TestBuildCallbacks(progressCallback, onSuccess));
        }

        @Override
        protected void executeBuildTask(Runnable task)
        {
            task.run();
        }

        private Path getLastLibraryPath()
        {
            return mLastLibraryPath;
        }
    }
}