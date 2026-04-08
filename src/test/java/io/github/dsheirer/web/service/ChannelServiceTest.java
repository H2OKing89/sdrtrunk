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

package io.github.dsheirer.web.service;

import io.github.dsheirer.controller.channel.Channel;
import io.github.dsheirer.controller.channel.ChannelProcessingManager;
import io.github.dsheirer.controller.channel.ChannelModel;
import io.github.dsheirer.module.decode.DecoderType;
import io.github.dsheirer.module.log.EventLogType;
import io.github.dsheirer.playlist.PlaylistManager;
import io.github.dsheirer.record.RecorderType;
import io.github.dsheirer.source.config.SourceConfigNone;
import io.github.dsheirer.web.FxThreadHelper;
import io.github.dsheirer.web.dto.ChannelRequestDTO;
import io.github.dsheirer.web.dto.ChannelTypeOptionsDTO;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ChannelServiceTest
{
    @BeforeEach
    void enableHeadless()
    {
        FxThreadHelper.setHeadless(true);
    }

    @AfterEach
    void disableHeadless()
    {
        FxThreadHelper.setHeadless(false);
    }

    @Test
    void getChannelTypeOptions_returnsSupportedRuntimeLists()
    {
        ChannelService service = new ChannelService(mock(PlaylistManager.class), mock(ChannelProcessingManager.class));

        ChannelTypeOptionsDTO options = service.getChannelTypeOptions();

        List<String> expectedDecoderTypes = DecoderType.PRIMARY_DECODERS.stream().map(Enum::name).toList();
        List<String> expectedAuxiliaryDecoders = DecoderType.AUX_DECODERS.stream().map(Enum::name).toList();
        List<String> expectedRecordingTypes = EnumSet.allOf(RecorderType.class).stream().map(Enum::name).toList();
        List<String> expectedEventLogTypes = EnumSet.allOf(EventLogType.class).stream()
            .filter(type -> type != EventLogType.BINARY_MESSAGE)
            .map(Enum::name)
            .toList();

        assertEquals(new HashSet<>(expectedDecoderTypes), new HashSet<>(options.decoderTypes()));
        assertEquals(new HashSet<>(expectedAuxiliaryDecoders), new HashSet<>(options.auxiliaryDecoders()));
        assertEquals(new HashSet<>(expectedRecordingTypes), new HashSet<>(options.recordingTypes()));
        assertEquals(new HashSet<>(expectedEventLogTypes), new HashSet<>(options.eventLogTypes()));
    }

    @Test
    void createChannel_parsesStringEncodedDecoderIntegers()
    {
        PlaylistManager playlistManager = mock(PlaylistManager.class);
        ChannelModel channelModel = mock(ChannelModel.class);
        when(playlistManager.getChannelModel()).thenReturn(channelModel);

        ChannelService service = new ChannelService(playlistManager, mock(ChannelProcessingManager.class));
        ChannelRequestDTO request = new ChannelRequestDTO();
        request.setName("Analog Test");
        request.setDecoderType("NBFM");
        request.setDecoderConfig(Map.of("talkgroup", "321"));

        assertEquals(321, ((Number)service.createChannel(request).getDecoderConfig().get("talkgroup")).intValue());
        verify(channelModel).addChannel(any(Channel.class));
    }

    @Test
    void createChannel_rejectsNonNumericIntegerConfig()
    {
        PlaylistManager playlistManager = mock(PlaylistManager.class);
        ChannelModel channelModel = mock(ChannelModel.class);
        when(playlistManager.getChannelModel()).thenReturn(channelModel);

        ChannelService service = new ChannelService(playlistManager, mock(ChannelProcessingManager.class));
        ChannelRequestDTO request = new ChannelRequestDTO();
        request.setName("Analog Test");
        request.setDecoderType("NBFM");
        request.setDecoderConfig(Map.of("talkgroup", "abc"));

        assertThrows(IllegalArgumentException.class, () -> service.createChannel(request));
    }

    @Test
    void createChannel_rejectsFractionalIntegerConfig()
    {
        PlaylistManager playlistManager = mock(PlaylistManager.class);
        ChannelModel channelModel = mock(ChannelModel.class);
        when(playlistManager.getChannelModel()).thenReturn(channelModel);

        ChannelService service = new ChannelService(playlistManager, mock(ChannelProcessingManager.class));
        ChannelRequestDTO request = new ChannelRequestDTO();
        request.setName("Analog Test");
        request.setDecoderType("NBFM");
        request.setDecoderConfig(Map.of("talkgroup", 321.5d));

        assertThrows(IllegalArgumentException.class, () -> service.createChannel(request));
    }

    @Test
    void updateChannel_rejectsFrequencyUpdatesForNonTunerSources()
    {
        PlaylistManager playlistManager = mock(PlaylistManager.class);
        ChannelModel channelModel = mock(ChannelModel.class);
        Channel existing = new Channel("Existing");
        SourceConfigNone sourceConfiguration = new SourceConfigNone();
        existing.setUuid("00000000-0000-0000-0000-000000000501");
        existing.setSourceConfiguration(sourceConfiguration);

        when(playlistManager.getChannelModel()).thenReturn(channelModel);
        when(channelModel.getChannels()).thenReturn(List.of(existing));

        ChannelService service = new ChannelService(playlistManager, mock(ChannelProcessingManager.class));
        ChannelRequestDTO request = new ChannelRequestDTO();
        request.setFrequencyHz(851_012_500L);

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.updateChannel(existing.getUuid(), request));

        assertEquals("Cannot set frequencyHz when channel source is not a tuner: SourceConfigNone",
                exception.getMessage());
        assertSame(sourceConfiguration, existing.getSourceConfiguration());
        verify(channelModel, never()).receive(any());
    }
}