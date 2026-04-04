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

import io.github.dsheirer.controller.channel.ChannelProcessingManager;
import io.github.dsheirer.playlist.PlaylistManager;
import io.github.dsheirer.web.dto.ChannelTypeOptionsDTO;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

class ChannelServiceTest
{
    @Test
    void getChannelTypeOptions_returnsSupportedRuntimeLists()
    {
        ChannelService service = new ChannelService(mock(PlaylistManager.class), mock(ChannelProcessingManager.class));

        ChannelTypeOptionsDTO options = service.getChannelTypeOptions();

        assertEquals(List.of("AM", "DMR", "LTR", "LTR_NET", "MPT1327", "NBFM", "PASSPORT",
                "P25_PHASE1", "P25_PHASE2"), options.decoderTypes());
        assertEquals(List.of("DCS", "FLEETSYNC2", "LJ_1200", "MDC1200", "TAIT_1200"),
                options.auxiliaryDecoders());
        assertEquals(List.of("AUDIO", "BASEBAND", "DEMODULATED_BIT_STREAM", "TRAFFIC_BASEBAND",
                "TRAFFIC_DEMODULATED_BIT_STREAM", "MBE_CALL_SEQUENCE", "TRAFFIC_MBE_CALL_SEQUENCE"),
                options.recordingTypes());
        assertEquals(List.of("DECODED_MESSAGE", "TRAFFIC_DECODED_MESSAGE", "CALL_EVENT", "TRAFFIC_CALL_EVENT"),
                options.eventLogTypes());
    }
}