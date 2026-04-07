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

import io.github.dsheirer.preference.UserPreferences;
import io.github.dsheirer.source.SourceException;
import io.github.dsheirer.source.tuner.Tuner;
import io.github.dsheirer.source.tuner.TunerType;
import io.github.dsheirer.source.tuner.rtl.RTL2832TunerController;
import io.github.dsheirer.source.tuner.manager.DiscoveredTuner;
import io.github.dsheirer.source.tuner.manager.TunerManager;
import io.github.dsheirer.source.tuner.manager.TunerStatus;
import io.github.dsheirer.source.tuner.ui.DiscoveredTunerModel;
import io.github.dsheirer.web.dto.TunerDTO;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TunerServiceTest
{
    @Test
    void updateTuner_appliesRtlBiasTOnSuccess() throws Exception
    {
        DiscoveredTuner discoveredTuner = mockRtlDiscoveredTunerSuccess("rtl-001");
        RTL2832TunerController controller =
                (RTL2832TunerController) discoveredTuner.getTuner().getTunerController();

        TunerService service = new TunerService(mockTunerManager(discoveredTuner), mock(UserPreferences.class));
        TunerDTO request = new TunerDTO();
        request.setBiasTEnabled(true);

        Optional<TunerDTO> response = assertDoesNotThrow(() -> service.updateTuner("rtl-001", request));

        assertTrue(response.isPresent());
        verify(controller).setBiasT(true);
    }

    @Test
    void updateTuner_wrapsUnexpectedRtlBiasTExceptions() throws Exception
    {
        TunerService service = new TunerService(mockTunerManager(mockRtlDiscoveredTuner("rtl-001",
                new RuntimeException("usb failure"))), mock(UserPreferences.class));
        TunerDTO request = new TunerDTO();
        request.setBiasTEnabled(true);

        SourceException exception = assertThrows(SourceException.class,
                () -> service.updateTuner("rtl-001", request));

        assertEquals("RTL2832 hardware error: usb failure", exception.getMessage());
        assertNotNull(exception.getCause(), "cause must be propagated");
        assertInstanceOf(RuntimeException.class, exception.getCause());
    }

    @Test
    void updateTuner_wrapsIllegalArgumentExceptionFromRtlBiasT() throws Exception
    {
        TunerService service = new TunerService(mockTunerManager(mockRtlDiscoveredTuner("rtl-001",
                new IllegalArgumentException("invalid bias-t state"))), mock(UserPreferences.class));
        TunerDTO request = new TunerDTO();
        request.setBiasTEnabled(true);

        SourceException exception = assertThrows(SourceException.class,
                () -> service.updateTuner("rtl-001", request));

        assertEquals("RTL2832 hardware error: invalid bias-t state", exception.getMessage());
        assertInstanceOf(IllegalArgumentException.class, exception.getCause());
    }

    @Test
    void updateTuner_returnsEmptyOptionalWhenTunerNotFound()
    {
        TunerService service = new TunerService(mockTunerManager(mockRtlDiscoveredTunerSuccess("rtl-001")),
                mock(UserPreferences.class));
        TunerDTO request = new TunerDTO();
        request.setBiasTEnabled(true);

        Optional<TunerDTO> response = assertDoesNotThrow(() -> service.updateTuner("nonexistent-id", request));

        assertTrue(response.isEmpty());
    }

    private static TunerManager mockTunerManager(DiscoveredTuner discoveredTuner)
    {
        TunerManager tunerManager = mock(TunerManager.class);
        DiscoveredTunerModel discoveredTunerModel = mock(DiscoveredTunerModel.class);
        when(tunerManager.getDiscoveredTunerModel()).thenReturn(discoveredTunerModel);
        when(discoveredTunerModel.getAvailableTuners()).thenReturn(List.of(discoveredTuner));
        return tunerManager;
    }

    private static DiscoveredTuner mockRtlDiscoveredTunerSuccess(String uniqueId)
    {
        return createSharedRtlDiscoveredTuner(uniqueId);
    }

    private static DiscoveredTuner mockRtlDiscoveredTuner(String uniqueId, RuntimeException biasTException)
    {
        DiscoveredTuner discoveredTuner = createSharedRtlDiscoveredTuner(uniqueId);
        RTL2832TunerController controller =
                (RTL2832TunerController) discoveredTuner.getTuner().getTunerController();
        doThrow(biasTException).when(controller).setBiasT(true);
        return discoveredTuner;
    }

    private static DiscoveredTuner createSharedRtlDiscoveredTuner(String uniqueId)
    {
        DiscoveredTuner discoveredTuner = mock(DiscoveredTuner.class);
        Tuner tuner = mock(Tuner.class);
        RTL2832TunerController controller = mock(RTL2832TunerController.class);

        when(discoveredTuner.hasTuner()).thenReturn(true);
        when(discoveredTuner.getTuner()).thenReturn(tuner);
        when(discoveredTuner.getTunerStatus()).thenReturn(TunerStatus.ENABLED);
        when(discoveredTuner.isEnabled()).thenReturn(true);

        when(tuner.getUniqueID()).thenReturn(uniqueId);
        when(tuner.getTunerController()).thenReturn(controller);
        when(tuner.getTunerType()).thenReturn(TunerType.RAFAELMICRO_R820T);
        when(tuner.getPreferredName()).thenReturn("RTL2832");

        return discoveredTuner;
    }
}