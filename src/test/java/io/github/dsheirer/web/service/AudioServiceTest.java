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

import io.github.dsheirer.audio.playback.AudioPlaybackDeviceDescriptor;
import java.lang.reflect.Method;
import javax.sound.sampled.AudioFormat;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AudioServiceTest
{
    private static Method sGetDescriptorIdMethod;

    @BeforeAll
    static void setUpReflection() throws Exception
    {
        sGetDescriptorIdMethod = AudioService.class
                .getDeclaredMethod("getDescriptorId", AudioPlaybackDeviceDescriptor.class);
        sGetDescriptorIdMethod.setAccessible(true);
    }

    @Test
    void getDescriptorId_appendsFallbackTokenWhenMixerIdentityIsUnknown() throws Exception
    {
        AudioFormat format = new AudioFormat(48_000.0f, 16, 2, true, false);
        AudioPlaybackDeviceDescriptor first = new AudioPlaybackDeviceDescriptor(null, format);
        AudioPlaybackDeviceDescriptor second = new AudioPlaybackDeviceDescriptor(null, format);

        String firstId = (String)sGetDescriptorIdMethod.invoke(null, first);
        String secondId = (String)sGetDescriptorIdMethod.invoke(null, second);

        assertTrue(firstId.startsWith("unknown|unknown|unknown|2|"));
        assertTrue(secondId.startsWith("unknown|unknown|unknown|2|"));
        assertNotEquals(firstId, secondId);
    }
}