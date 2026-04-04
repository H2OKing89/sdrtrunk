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

package io.github.dsheirer.web.bridge;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.junit.jupiter.api.Test;
import org.springframework.web.socket.BinaryMessage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

class WebSpectralServiceTest
{
    @Test
    void buildSpectrumFrame_supportsZeroBins()
    {
        BinaryMessage message = WebSpectralService.buildSpectrumFrame(162_550_000L, 2_048_000.0f, new float[0]);

        assertEquals(Long.BYTES + Float.BYTES + Character.BYTES, message.getPayloadLength());

        ByteBuffer payload = message.getPayload().duplicate().order(ByteOrder.BIG_ENDIAN);
        assertEquals(162_550_000L, payload.getLong());
        assertEquals(2_048_000.0f, payload.getFloat(), 0.0f);
        assertEquals(0, payload.getChar());
        assertFalse(payload.hasRemaining());
    }

    @Test
    void buildSpectrumFrame_supportsMaxUint16BinCount()
    {
        float[] results = new float[65_535];
        results[0] = -1.25f;
        results[results.length - 1] = -99.5f;

        BinaryMessage message = WebSpectralService.buildSpectrumFrame(851_012_500L, 96_000.0f, results);

        assertEquals(Long.BYTES + Float.BYTES + Character.BYTES + results.length * Float.BYTES,
                message.getPayloadLength());

        ByteBuffer payload = message.getPayload().duplicate().order(ByteOrder.BIG_ENDIAN);
        assertEquals(851_012_500L, payload.getLong());
        assertEquals(96_000.0f, payload.getFloat(), 0.0f);
        assertEquals(65_535, payload.getChar());
        assertEquals(-1.25f, payload.getFloat(), 0.0f);
        payload.position(message.getPayloadLength() - Float.BYTES);
        assertEquals(-99.5f, payload.getFloat(), 0.0f);
    }

    @Test
    void buildSpectrumFrame_rejectsBinCountsLargerThanUint16()
    {
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> WebSpectralService.buildSpectrumFrame(1L, 1.0f, new float[65_536]));

        assertEquals("Spectrum bin count 65536 exceeds uint16 header capacity of 65535", exception.getMessage());
    }
}