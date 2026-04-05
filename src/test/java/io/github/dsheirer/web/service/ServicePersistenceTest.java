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

import io.github.dsheirer.alias.Alias;
import io.github.dsheirer.alias.AliasModel;
import io.github.dsheirer.alias.id.broadcast.BroadcastChannel;
import io.github.dsheirer.audio.broadcast.BroadcastConfiguration;
import io.github.dsheirer.audio.broadcast.BroadcastModel;
import io.github.dsheirer.audio.broadcast.broadcastify.BroadcastifyCallConfiguration;
import io.github.dsheirer.audio.broadcast.icecast.IcecastHTTPConfiguration;
import io.github.dsheirer.controller.channel.Channel;
import io.github.dsheirer.controller.channel.ChannelProcessingManager;
import io.github.dsheirer.controller.channel.ChannelEvent;
import io.github.dsheirer.controller.channel.ChannelModel;
import io.github.dsheirer.controller.channel.map.ChannelMap;
import io.github.dsheirer.controller.channel.map.ChannelMapModel;
import io.github.dsheirer.playlist.PlaylistManager;
import io.github.dsheirer.web.FxThreadHelper;
import io.github.dsheirer.web.dto.AliasRequestDTO;
import io.github.dsheirer.web.dto.BroadcastConfigDTO;
import io.github.dsheirer.web.dto.ChannelMapDTO;
import io.github.dsheirer.web.dto.ChannelRequestDTO;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Verifies that service facade mutation methods dispatch to the correct domain-model methods
 * and schedule a playlist save — confirming that REST CRUD changes are reflected in the
 * JavaFX-side observable models and will be persisted correctly.
 *
 * <p>{@link FxThreadHelper#setHeadless(boolean)} is used so that {@code runOnFxThread()}
 * executes inline without a running JavaFX toolkit.
 */
class ServicePersistenceTest
{
    private static final String CHANNEL_UUID_EXISTING = "00000000-0000-0000-0000-000000000101";
    private static final String CHANNEL_UUID_DELETE = "00000000-0000-0000-0000-000000000102";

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

    // =========================================================================
    // ChannelService — mutations reach ChannelModel
    // =========================================================================

    @Test
    void createChannel_dispatchesAddChannelToModel()
    {
        PlaylistManager pm = mock(PlaylistManager.class);
        ChannelProcessingManager cpm = mock(ChannelProcessingManager.class);
        ChannelModel channelModel = mock(ChannelModel.class);
        when(pm.getChannelModel()).thenReturn(channelModel);

        ChannelService service = new ChannelService(pm, cpm);
        ChannelRequestDTO req = new ChannelRequestDTO();
        req.setName("Test Channel");
        req.setDecoderType("P25_PHASE1");

        service.createChannel(req);

        verify(channelModel).addChannel(any(Channel.class));
    }

    @Test
    void updateChannel_dispatchesChangeEventToChannelModel()
    {
        PlaylistManager pm = mock(PlaylistManager.class);
        ChannelProcessingManager cpm = mock(ChannelProcessingManager.class);
        ChannelModel channelModel = mock(ChannelModel.class);

        Channel existing = new Channel("existing");
        existing.setUuid(CHANNEL_UUID_EXISTING);
        when(pm.getChannelModel()).thenReturn(channelModel);
        when(channelModel.getChannels()).thenReturn(List.of(existing));

        ChannelService service = new ChannelService(pm, cpm);
        ChannelRequestDTO req = new ChannelRequestDTO();
        req.setName("Updated Name");

        service.updateChannel(CHANNEL_UUID_EXISTING, req);

        // updateChannel dispatches NOTIFICATION_CONFIGURATION_CHANGE via ChannelModel.receive()
        verify(channelModel).receive(any(ChannelEvent.class));
    }

    @Test
    void deleteChannel_dispatchesRemoveChannelToModel()
    {
        PlaylistManager pm = mock(PlaylistManager.class);
        ChannelProcessingManager cpm = mock(ChannelProcessingManager.class);
        ChannelModel channelModel = mock(ChannelModel.class);

        Channel existing = new Channel("to-delete");
        existing.setUuid(CHANNEL_UUID_DELETE);
        when(pm.getChannelModel()).thenReturn(channelModel);
        when(channelModel.getChannels()).thenReturn(List.of(existing));

        ChannelService service = new ChannelService(pm, cpm);
        boolean deleted = service.deleteChannel(CHANNEL_UUID_DELETE);

        assertTrue(deleted);
        verify(channelModel).removeChannel(existing);
    }

    @Test
    void deleteChannel_returnsFalse_whenNotFound()
    {
        PlaylistManager pm = mock(PlaylistManager.class);
        ChannelProcessingManager cpm = mock(ChannelProcessingManager.class);
        ChannelModel channelModel = mock(ChannelModel.class);
        when(pm.getChannelModel()).thenReturn(channelModel);
        when(channelModel.getChannels()).thenReturn(List.of());

        ChannelService service = new ChannelService(pm, cpm);
        boolean deleted = service.deleteChannel("no-such-uuid");

        assertFalse(deleted);
    }

    @Test
    void updateChannel_returnsEmpty_whenNotFound()
    {
        PlaylistManager pm = mock(PlaylistManager.class);
        ChannelProcessingManager cpm = mock(ChannelProcessingManager.class);
        ChannelModel channelModel = mock(ChannelModel.class);
        when(pm.getChannelModel()).thenReturn(channelModel);
        when(channelModel.getChannels()).thenReturn(List.of());

        ChannelService service = new ChannelService(pm, cpm);
        boolean updated = service.updateChannel("no-such-uuid", new ChannelRequestDTO()).isPresent();

        assertFalse(updated);
    }

    // =========================================================================
    // AliasService — mutations reach AliasModel
    // =========================================================================

    @Test
    void createAlias_callsAddAliasAndSchedulesSave()
    {
        PlaylistManager pm = mock(PlaylistManager.class);
        AliasModel aliasModel = mock(AliasModel.class);
        when(pm.getAliasModel()).thenReturn(aliasModel);

        AliasService service = new AliasService(pm);
        AliasRequestDTO req = new AliasRequestDTO();
        req.setName("Test Alias");
        req.setAliasListName("Default");

        service.createAlias(req);

        org.mockito.InOrder inOrder = inOrder(aliasModel, pm);
        inOrder.verify(aliasModel).addAlias(any(Alias.class));
        inOrder.verify(pm).schedulePlaylistSave();
    }

    @Test
    void updateAlias_callsApplyRequestAndSchedulesSave()
    {
        PlaylistManager pm = mock(PlaylistManager.class);
        AliasModel aliasModel = mock(AliasModel.class);

        Alias existing = new Alias("existing");
        existing.setUuid("a1b2c3d4-e5f6-1234-89ab-000000000002");
        when(pm.getAliasModel()).thenReturn(aliasModel);
        when(aliasModel.getAliases()).thenReturn(List.of(existing));

        AliasService service = new AliasService(pm);
        AliasRequestDTO req = new AliasRequestDTO();
        req.setName("Updated Alias");

        service.updateAlias("a1b2c3d4-e5f6-1234-89ab-000000000002", req);

        verify(pm).schedulePlaylistSave();
    }

    @Test
    void deleteAlias_callsRemoveAliasAndSchedulesSave()
    {
        PlaylistManager pm = mock(PlaylistManager.class);
        AliasModel aliasModel = mock(AliasModel.class);

        Alias existing = new Alias("existing");
        existing.setUuid("a1b2c3d4-e5f6-1234-89ab-000000000001");
        when(pm.getAliasModel()).thenReturn(aliasModel);
        when(aliasModel.getAliases()).thenReturn(List.of(existing));

        AliasService service = new AliasService(pm);
        boolean deleted = service.deleteAlias("a1b2c3d4-e5f6-1234-89ab-000000000001");

        assertTrue(deleted);
        org.mockito.InOrder inOrder = inOrder(aliasModel, pm);
        inOrder.verify(aliasModel).removeAlias(existing);
        inOrder.verify(pm).schedulePlaylistSave();
    }

    // =========================================================================
    // ChannelMapService — mutations reach ChannelMapModel and schedule save
    // =========================================================================

    @Test
    void createChannelMap_callsAddChannelMapAndSchedulesSave()
    {
        PlaylistManager pm = mock(PlaylistManager.class);
        ChannelMapModel mapModel = mock(ChannelMapModel.class);
        when(pm.getChannelMapModel()).thenReturn(mapModel);

        ChannelMapService service = new ChannelMapService(pm);
        ChannelMapDTO req = new ChannelMapDTO(null, "Test Map", null);

        service.createChannelMap(req);

        org.mockito.InOrder inOrder = inOrder(mapModel, pm);
        inOrder.verify(mapModel).addChannelMap(any(ChannelMap.class));
        inOrder.verify(pm).schedulePlaylistSave();
    }

    @Test
    void deleteChannelMap_callsRemoveChannelMapAndSchedulesSave()
    {
        PlaylistManager pm = mock(PlaylistManager.class);
        ChannelMapModel mapModel = mock(ChannelMapModel.class);
        String mapUuid = "00000000-0000-0000-0000-000000000123";

        ChannelMap existing = new ChannelMap("to-delete");
        existing.setUuid(mapUuid);
        when(pm.getChannelMapModel()).thenReturn(mapModel);
        when(mapModel.getChannelMaps()).thenReturn(
                javafx.collections.FXCollections.observableArrayList(existing));

        ChannelMapService service = new ChannelMapService(pm);
        boolean deleted = service.deleteChannelMap(mapUuid);

        assertTrue(deleted);
        org.mockito.InOrder inOrder = inOrder(mapModel, pm);
        inOrder.verify(mapModel).removeChannelMap(existing);
        inOrder.verify(pm).schedulePlaylistSave();
    }

    @Test
    void createChannelMap_safeToInt_throwsOnOutOfRangeFrequency()
    {
        PlaylistManager pm = mock(PlaylistManager.class);
        ChannelMapModel mapModel = mock(ChannelMapModel.class);
        when(pm.getChannelMapModel()).thenReturn(mapModel);

        ChannelMapService service = new ChannelMapService(pm);
        // baseFrequencyHz exceeds Integer.MAX_VALUE — safeToInt must reject it
        long outOfRange = (long) Integer.MAX_VALUE + 1;
        ChannelMapDTO.RangeDTO range = new ChannelMapDTO.RangeDTO(0, 8192, outOfRange, 6250);
        ChannelMapDTO req = new ChannelMapDTO(null, "Overflow Map", List.of(range));

        assertThrows(IllegalArgumentException.class, () -> service.createChannelMap(req));
    }

    // =========================================================================
    // BroadcastService — mutations reach BroadcastModel and schedule save
    // =========================================================================

    @Test
    void createBroadcastConfig_callsAddBroadcastConfigAndSchedulesSave()
    {
        PlaylistManager pm = mock(PlaylistManager.class);
        BroadcastModel broadcastModel = mock(BroadcastModel.class);
        when(pm.getBroadcastModel()).thenReturn(broadcastModel);
        AliasModel aliasModel = mock(AliasModel.class);
        when(pm.getAliasModel()).thenReturn(aliasModel);
        when(aliasModel.getAliases()).thenReturn(List.of());

        BroadcastService service = new BroadcastService(pm);
        BroadcastConfigDTO req = new BroadcastConfigDTO();
        req.setName("My Feed");
        req.setType("BROADCASTIFY_CALL");
        req.setHost("streaming.broadcastify.com");
        req.setPort(80);

        service.createBroadcastConfig(req);

        org.mockito.InOrder inOrder = inOrder(broadcastModel, pm);
        inOrder.verify(broadcastModel).addBroadcastConfiguration(any(BroadcastConfiguration.class));
        inOrder.verify(pm).schedulePlaylistSave();
    }

    @Test
    void createBroadcastConfig_appliesTypeSpecificFields()
    {
        PlaylistManager pm = mock(PlaylistManager.class);
        BroadcastModel broadcastModel = mock(BroadcastModel.class);
        AliasModel aliasModel = mock(AliasModel.class);
        when(pm.getBroadcastModel()).thenReturn(broadcastModel);
        when(pm.getAliasModel()).thenReturn(aliasModel);
        when(aliasModel.getAliases()).thenReturn(List.of());

        BroadcastService service = new BroadcastService(pm);
        BroadcastConfigDTO req = new BroadcastConfigDTO();
        req.setName("Ops Feed");
        req.setType("ICECAST_HTTP");
        req.setHost("icecast.example.com");
        req.setPort(8443);
        req.setEnabled(true);
        req.setMountPoint("ops");
        req.setPassword("secret");
        req.setGenre("Scanner");
        req.setDescription("County dispatch");
        req.setBitRate(32);

        service.createBroadcastConfig(req);

        org.mockito.ArgumentCaptor<BroadcastConfiguration> captor = org.mockito.ArgumentCaptor.forClass(BroadcastConfiguration.class);
        verify(broadcastModel).addBroadcastConfiguration(captor.capture());

        IcecastHTTPConfiguration created = assertInstanceOf(IcecastHTTPConfiguration.class, captor.getValue());
        assertEquals("Ops Feed", created.getName());
        assertEquals("icecast.example.com", created.getHost());
        assertEquals(8443, created.getPort());
        assertEquals("/ops", created.getMountPoint());
        assertEquals("secret", created.getPassword());
        assertEquals("Scanner", created.getGenre());
        assertEquals("County dispatch", created.getDescription());
        assertEquals(32, created.getBitRate());
    }

    @Test
    void updateBroadcastConfig_renamesAssignedAliasIdentifiersAndReturnsAliasLists()
    {
        PlaylistManager pm = mock(PlaylistManager.class);
        BroadcastModel broadcastModel = mock(BroadcastModel.class);
        AliasModel aliasModel = mock(AliasModel.class);
        when(pm.getBroadcastModel()).thenReturn(broadcastModel);
        when(pm.getAliasModel()).thenReturn(aliasModel);

        String broadcastUuid = "00000000-0000-0000-0000-000000000457";
        BroadcastifyCallConfiguration config = new BroadcastifyCallConfiguration();
        config.setUuid(broadcastUuid);
        config.setName("Old Feed");
        config.setEnabled(true);
        when(broadcastModel.getBroadcastConfigurations()).thenReturn(List.of(config));

        Alias alias = new Alias("Ops Dispatch");
        alias.setAliasListName("Ops");
        BroadcastChannel channel = new BroadcastChannel();
        channel.setChannelName("Old Feed");
        alias.addAliasID(channel);
        when(aliasModel.getAliases()).thenReturn(List.of(alias));

        BroadcastService service = new BroadcastService(pm);
        BroadcastConfigDTO req = new BroadcastConfigDTO();
        req.setName("New Feed");
        req.setEnabled(true);

        BroadcastConfigDTO updated = service.updateBroadcastConfig(broadcastUuid, req).orElseThrow();

        assertTrue(alias.getAliasIdentifiers().stream().anyMatch(id -> id instanceof BroadcastChannel bc && "New Feed".equals(bc.getChannelName())));
        assertFalse(alias.getAliasIdentifiers().stream().anyMatch(id -> id instanceof BroadcastChannel bc && "Old Feed".equals(bc.getChannelName())));
        assertEquals(List.of("Ops"), updated.getAliasListNames());
    }

    @Test
    void updateBroadcastConfig_rejectsDuplicateName()
    {
        PlaylistManager pm = mock(PlaylistManager.class);
        BroadcastModel broadcastModel = mock(BroadcastModel.class);
        AliasModel aliasModel = mock(AliasModel.class);
        when(pm.getBroadcastModel()).thenReturn(broadcastModel);
        when(pm.getAliasModel()).thenReturn(aliasModel);
        when(aliasModel.getAliases()).thenReturn(List.of());

        String targetUuid = "00000000-0000-0000-0000-000000000601";
        String existingUuid = "00000000-0000-0000-0000-000000000602";

        BroadcastifyCallConfiguration target = new BroadcastifyCallConfiguration();
        target.setUuid(targetUuid);
        target.setName("Ops Feed");

        BroadcastifyCallConfiguration existing = new BroadcastifyCallConfiguration();
        existing.setUuid(existingUuid);
        existing.setName("Primary Feed");

        when(broadcastModel.getBroadcastConfigurations()).thenReturn(List.of(target, existing));

        BroadcastService service = new BroadcastService(pm);
        BroadcastConfigDTO req = new BroadcastConfigDTO();
        req.setName("Primary Feed");

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.updateBroadcastConfig(targetUuid, req));

        assertEquals("Broadcast configuration name already exists: Primary Feed", exception.getMessage());
    }

    @Test
    void deleteBroadcastConfig_callsRemoveBroadcastConfigAndSchedulesSave()
    {
        PlaylistManager pm = mock(PlaylistManager.class);
        BroadcastModel broadcastModel = mock(BroadcastModel.class);
        AliasModel aliasModel = mock(AliasModel.class);
        String broadcastUuid = "00000000-0000-0000-0000-000000000456";

        BroadcastifyCallConfiguration config = new BroadcastifyCallConfiguration();
        config.setUuid(broadcastUuid);
        config.setName("Ops Feed");
        when(pm.getBroadcastModel()).thenReturn(broadcastModel);
        when(pm.getAliasModel()).thenReturn(aliasModel);
        when(broadcastModel.getBroadcastConfigurations()).thenReturn(List.of(config));

        Alias alias = new Alias("Ops Dispatch");
        alias.setAliasListName("Ops");
        BroadcastChannel channel = new BroadcastChannel();
        channel.setChannelName("Ops Feed");
        alias.addAliasID(channel);
        when(aliasModel.getAliases()).thenReturn(List.of(alias));

        BroadcastService service = new BroadcastService(pm);
        boolean deleted = service.deleteBroadcastConfig(broadcastUuid);

        assertTrue(deleted);
        assertFalse(alias.getAliasIdentifiers().stream().anyMatch(id -> id instanceof BroadcastChannel bc && "Ops Feed".equals(bc.getChannelName())));
        org.mockito.InOrder inOrder = inOrder(broadcastModel, pm);
        inOrder.verify(broadcastModel).removeBroadcastConfiguration(config);
        inOrder.verify(pm).schedulePlaylistSave();
    }
}
