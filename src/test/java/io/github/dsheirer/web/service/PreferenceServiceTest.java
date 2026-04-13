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

import io.github.dsheirer.audio.broadcast.PatchGroupStreamingOption;
import io.github.dsheirer.audio.convert.InputAudioFormat;
import io.github.dsheirer.audio.convert.MP3Setting;
import io.github.dsheirer.gui.preference.playback.ToneFrequency;
import io.github.dsheirer.gui.preference.playback.ToneVolume;
import io.github.dsheirer.preference.application.ApplicationPreference;
import io.github.dsheirer.preference.decoder.JmbeLibraryPreference;
import io.github.dsheirer.preference.directory.DirectoryPreference;
import io.github.dsheirer.preference.TimestampFormat;
import io.github.dsheirer.preference.UserPreferences;
import io.github.dsheirer.preference.duplicate.CallManagementPreference;
import io.github.dsheirer.preference.event.DecodeEventPreference;
import io.github.dsheirer.preference.mp3.MP3Preference;
import io.github.dsheirer.preference.playback.PlaybackPreference;
import io.github.dsheirer.preference.web.WebServerPreference;
import java.util.Map;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class PreferenceServiceTest
{
    @Test
    void getPreferences_returnsMp3LabelsAndNormalizeFlag()
    {
        UserPreferences userPreferences = mock(UserPreferences.class);
        MP3Preference mp3Preference = mock(MP3Preference.class);
        when(userPreferences.getMP3Preference()).thenReturn(mp3Preference);
        when(mp3Preference.getMP3Setting()).thenReturn(MP3Setting.CBR_16);
        when(mp3Preference.getAudioSampleRate()).thenReturn(InputAudioFormat.SR_16000);
        when(mp3Preference.isNormalizeAudioBeforeEncode()).thenReturn(true);

        PreferenceService service = new PreferenceService(userPreferences);

        Map<String, Object> preferences = service.getPreferences("mp3").orElseThrow();

        assertEquals(true, preferences.get("normalizeAudioBeforeEncode"));
        Map<?, ?> firstSetting = (Map<?, ?>)((java.util.List<?>)preferences.get("availableMp3Settings")).getFirst();
        assertEquals(MP3Setting.CBR_16.name(), firstSetting.get("value"));
        assertEquals(MP3Setting.CBR_16.toString(), firstSetting.get("label"));
    }

    @Test
    void getPreferences_returnsJmbeAlertPreference()
    {
        UserPreferences userPreferences = mock(UserPreferences.class);
        JmbeLibraryPreference jmbeLibraryPreference = mock(JmbeLibraryPreference.class);
        when(userPreferences.getJmbeLibraryPreference()).thenReturn(jmbeLibraryPreference);
        when(jmbeLibraryPreference.getAlertIfMissingLibraryRequired()).thenReturn(true);

        PreferenceService service = new PreferenceService(userPreferences);

        Map<String, Object> preferences = service.getPreferences("jmbe").orElseThrow();

        assertEquals(true, preferences.get("alertIfMissingLibraryRequired"));
    }

    @Test
    void getPreferences_returnsExtendedDirectoriesFields()
    {
        UserPreferences userPreferences = mock(UserPreferences.class);
        DirectoryPreference directoryPreference = mock(DirectoryPreference.class);
        when(userPreferences.getDirectoryPreference()).thenReturn(directoryPreference);
        when(directoryPreference.getDirectoryApplicationRoot()).thenReturn(Path.of("/app"));
        when(directoryPreference.getDirectoryApplicationLog()).thenReturn(Path.of("/app/logs"));
        when(directoryPreference.getDirectoryConfiguration()).thenReturn(Path.of("/app/configuration"));
        when(directoryPreference.getDirectoryRecording()).thenReturn(Path.of("/app/recordings"));
        when(directoryPreference.getDirectoryEventLog()).thenReturn(Path.of("/app/event_logs"));
        when(directoryPreference.getDirectoryJmbe()).thenReturn(Path.of("/app/jmbe"));
        when(directoryPreference.getDirectoryScreenCapture()).thenReturn(Path.of("/app/screen_captures"));
        when(directoryPreference.getDirectoryPlaylist()).thenReturn(Path.of("/app/playlists"));
        when(directoryPreference.getDirectoryStreaming()).thenReturn(Path.of("/app/streaming"));
        when(directoryPreference.getDirectoryMaxUsageEventLogs()).thenReturn(200);
        when(directoryPreference.getDirectoryMaxUsageRecordings()).thenReturn(2000);

        PreferenceService service = new PreferenceService(userPreferences);

        Map<String, Object> preferences = service.getPreferences("directories").orElseThrow();

        assertEquals("/app", preferences.get("applicationRoot"));
        assertEquals("/app/configuration", preferences.get("configuration"));
        assertEquals("/app/jmbe", preferences.get("jmbeLibraries"));
        assertEquals(200, preferences.get("maxUsageEventLogsMb"));
        assertEquals(2000, preferences.get("maxUsageRecordingsMb"));
    }

    @Test
    void updatePreferences_acceptsValidApplicationTimeout()
    {
        UserPreferences userPreferences = mock(UserPreferences.class);
        ApplicationPreference applicationPreference = mock(ApplicationPreference.class);
        when(userPreferences.getApplicationPreference()).thenReturn(applicationPreference);

        PreferenceService service = new PreferenceService(userPreferences);

        service.updatePreferences("application", Map.of("channelAutoStartTimeout", 30));

        verify(applicationPreference).setChannelAutoStartTimeout(30);
    }

    @Test
    void updatePreferences_acceptsValidWebMutationRateLimitAtIntMax()
    {
        UserPreferences userPreferences = mock(UserPreferences.class);
        WebServerPreference webServerPreference = mock(WebServerPreference.class);
        when(userPreferences.getWebServerPreference()).thenReturn(webServerPreference);

        PreferenceService service = new PreferenceService(userPreferences);

        service.updatePreferences("web", Map.of("mutationRateLimitRps", Integer.MAX_VALUE));

        verify(webServerPreference).setMutationRateLimitRps(Integer.MAX_VALUE);
    }

    @Test
    void updatePreferences_rejectsOutOfRangeIntegerValues()
    {
        UserPreferences userPreferences = mock(UserPreferences.class);
        WebServerPreference webServerPreference = mock(WebServerPreference.class);
        when(userPreferences.getWebServerPreference()).thenReturn(webServerPreference);

        PreferenceService service = new PreferenceService(userPreferences);

        assertThrows(IllegalArgumentException.class,
                () -> service.updatePreferences("web",
                        Map.of("mutationRateLimitRps", (long)Integer.MAX_VALUE + 1L)));

        verifyNoInteractions(webServerPreference);
    }

    @Test
    void updatePreferences_rejectsChannelAutoStartTimeoutAbove30()
    {
        UserPreferences userPreferences = mock(UserPreferences.class);
        ApplicationPreference applicationPreference = mock(ApplicationPreference.class);
        when(userPreferences.getApplicationPreference()).thenReturn(applicationPreference);

        PreferenceService service = new PreferenceService(userPreferences);

        assertThrows(IllegalArgumentException.class,
                () -> service.updatePreferences("application", Map.of("channelAutoStartTimeout", 31)));

        verify(applicationPreference, never()).setChannelAutoStartTimeout(anyInt());
    }

    @Test
    void updatePreferences_rejectsBlankEnumValues()
    {
        UserPreferences userPreferences = mock(UserPreferences.class);
        DecodeEventPreference decodeEventPreference = mock(DecodeEventPreference.class);
        when(userPreferences.getDecodeEventPreference()).thenReturn(decodeEventPreference);

        PreferenceService service = new PreferenceService(userPreferences);

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.updatePreferences("display", Map.of("timestampFormat", "   ")));

        assertTrue(exception.getMessage().contains("timestampFormat"));
        verify(decodeEventPreference, never()).setTimestampFormat(any());
    }

    @Test
    void updatePreferences_acceptsValidTimestampFormat()
    {
        UserPreferences userPreferences = mock(UserPreferences.class);
        DecodeEventPreference decodeEventPreference = mock(DecodeEventPreference.class);
        when(userPreferences.getDecodeEventPreference()).thenReturn(decodeEventPreference);
        when(decodeEventPreference.getTimestampFormat()).thenReturn(TimestampFormat.TIMESTAMP_DEFAULT);

        PreferenceService service = new PreferenceService(userPreferences);

        service.updatePreferences("display", Map.of("timestampFormat", TimestampFormat.TIMESTAMP_DEFAULT.name()));

        verify(decodeEventPreference).setTimestampFormat(TimestampFormat.TIMESTAMP_DEFAULT);
    }

    @Test
    void updatePreferences_acceptsPatchGroupStreamingOption()
    {
        UserPreferences userPreferences = mock(UserPreferences.class);
        CallManagementPreference callManagementPreference = mock(CallManagementPreference.class);
        when(userPreferences.getCallManagementPreference()).thenReturn(callManagementPreference);
        when(callManagementPreference.getPatchGroupStreamingOption()).thenReturn(PatchGroupStreamingOption.PATCH_GROUP);

        PreferenceService service = new PreferenceService(userPreferences);

        service.updatePreferences("calls", Map.of("patchGroupStreamingOption", PatchGroupStreamingOption.TALKGROUPS.name()));

        verify(callManagementPreference).setPatchGroupStreamingOption(PatchGroupStreamingOption.TALKGROUPS);
    }

    @Test
    void updatePreferences_acceptsMp3NormalizeAudio()
    {
        UserPreferences userPreferences = mock(UserPreferences.class);
        MP3Preference mp3Preference = mock(MP3Preference.class);
        when(userPreferences.getMP3Preference()).thenReturn(mp3Preference);
        when(mp3Preference.getMP3Setting()).thenReturn(MP3Setting.CBR_16);
        when(mp3Preference.getAudioSampleRate()).thenReturn(InputAudioFormat.SR_16000);
        when(mp3Preference.isNormalizeAudioBeforeEncode()).thenReturn(false);

        PreferenceService service = new PreferenceService(userPreferences);

        service.updatePreferences("mp3", Map.of("normalizeAudioBeforeEncode", true));

        verify(mp3Preference).setNormalizeAudioBeforeEncode(true);
    }

    @Test
    void updatePreferences_acceptsJmbeAlertPreference()
    {
        UserPreferences userPreferences = mock(UserPreferences.class);
        JmbeLibraryPreference jmbeLibraryPreference = mock(JmbeLibraryPreference.class);
        when(userPreferences.getJmbeLibraryPreference()).thenReturn(jmbeLibraryPreference);
        when(jmbeLibraryPreference.getAlertIfMissingLibraryRequired()).thenReturn(true);

        PreferenceService service = new PreferenceService(userPreferences);

        service.updatePreferences("jmbe", Map.of("alertIfMissingLibraryRequired", false));

        verify(jmbeLibraryPreference).setAlertIfMissingLibraryRequired(false);
    }

    @Test
    void updatePreferences_acceptsAudioToneEnums()
    {
        UserPreferences userPreferences = mock(UserPreferences.class);
        PlaybackPreference playbackPreference = mock(PlaybackPreference.class);
        when(userPreferences.getPlaybackPreference()).thenReturn(playbackPreference);
        when(playbackPreference.getStartToneFrequency()).thenReturn(ToneFrequency.F700);
        when(playbackPreference.getStartToneVolume()).thenReturn(ToneVolume.V3);
        when(playbackPreference.getDropToneFrequency()).thenReturn(ToneFrequency.F500);
        when(playbackPreference.getDropToneVolume()).thenReturn(ToneVolume.V3);

        PreferenceService service = new PreferenceService(userPreferences);

        service.updatePreferences("audio", Map.of(
                "startToneFrequency", ToneFrequency.F900.name(),
                "startToneVolume", ToneVolume.V4.name(),
                "dropToneFrequency", ToneFrequency.F600.name(),
                "dropToneVolume", ToneVolume.V2.name()
        ));

        verify(playbackPreference).setStartToneFrequency(ToneFrequency.F900);
        verify(playbackPreference).setStartToneVolume(ToneVolume.V4);
        verify(playbackPreference).setDropToneFrequency(ToneFrequency.F600);
        verify(playbackPreference).setDropToneVolume(ToneVolume.V2);
    }
}