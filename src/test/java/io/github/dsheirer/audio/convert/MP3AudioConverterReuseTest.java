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

package io.github.dsheirer.audio.convert;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MP3AudioConverterReuseTest
{
    private static final int MIN_EXPECTED_MP3_BYTES = 1_200;

    @Test
    void reusesConverterAcrossMultipleConvertCalls()
    {
        MP3AudioConverter converter = new MP3AudioConverter(InputAudioFormat.SR_8000, MP3Setting.CBR_16, false);

        List<byte[]> first = new ArrayList<>(converter.convert(List.of(new float[8_000])));
        first.addAll(converter.flush());

        List<byte[]> second = new ArrayList<>(converter.convert(List.of(new float[8_000])));
        second.addAll(converter.flush());

        assertFalse(first.isEmpty(), "first conversion should produce MP3 output");
        assertFalse(second.isEmpty(), "second conversion should produce MP3 output");

        int totalFirst = first.stream().mapToInt(chunk -> chunk.length).sum();
        int totalSecond = second.stream().mapToInt(chunk -> chunk.length).sum();

        assertTrue(totalFirst >= MIN_EXPECTED_MP3_BYTES,
                "first conversion should produce plausible MP3 byte count");
        assertTrue(totalSecond >= MIN_EXPECTED_MP3_BYTES,
                "second conversion should produce plausible MP3 byte count");
    }

    @Test
    void reusesConverterAcrossMultipleConvertCalls_withNonSilentData()
    {
        MP3AudioConverter converter = new MP3AudioConverter(InputAudioFormat.SR_8000, MP3Setting.CBR_16, false);

        // Non-silent sine wave at 440 Hz
        float[] sine440 = new float[8_000];
        for(int i = 0; i < sine440.length; i++)
        {
            sine440[i] = (float) Math.sin(2 * Math.PI * 440.0 * i / 8_000.0);
        }

        List<byte[]> first = new ArrayList<>(converter.convert(List.of(sine440)));
        first.addAll(converter.flush());

        // Different non-silent sine wave at 880 Hz
        float[] sine880 = new float[8_000];
        for(int i = 0; i < sine880.length; i++)
        {
            sine880[i] = (float) Math.sin(2 * Math.PI * 880.0 * i / 8_000.0);
        }

        List<byte[]> second = new ArrayList<>(converter.convert(List.of(sine880)));
        second.addAll(converter.flush());

        assertTrue(first.size() > 0, "first conversion of non-silent data should produce MP3 output");
        assertTrue(second.size() > 0, "second conversion of non-silent data should produce MP3 output");

        byte[] firstChunk = first.get(0);
        byte[] secondChunk = second.get(0);

        assertTrue(firstChunk.length >= 2, "first chunk must be at least 2 bytes");
        assertTrue(secondChunk.length >= 2, "second chunk must be at least 2 bytes");
        assertTrue((firstChunk[0] & 0xFF) == 0xFF && (firstChunk[1] & 0xE0) == 0xE0,
                "first chunk should start with MP3 frame sync bits");
        assertTrue((secondChunk[0] & 0xFF) == 0xFF && (secondChunk[1] & 0xE0) == 0xE0,
                "second chunk should start with MP3 frame sync bits");
    }
}