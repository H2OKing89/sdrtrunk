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

import io.github.dsheirer.preference.application.ApplicationPreference;
import io.github.dsheirer.preference.TimestampFormat;
import io.github.dsheirer.preference.UserPreferences;
import io.github.dsheirer.preference.event.DecodeEventPreference;
import io.github.dsheirer.preference.web.WebServerPreference;
import java.util.Map;
import org.junit.jupiter.api.Test;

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
}