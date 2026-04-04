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
import java.lang.reflect.Field;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

class CalibrationServiceTest
{
    @Test
    void resetCalibrations_rejectsWhileRunIsActive() throws Exception
    {
        CalibrationService service = new CalibrationService(mock(UserPreferences.class));
        Field runningField = CalibrationService.class.getDeclaredField("mRunning");
        runningField.setAccessible(true);
        ((AtomicBoolean)runningField.get(service)).set(true);

        IllegalStateException exception = assertThrows(IllegalStateException.class, service::resetCalibrations);

        assertEquals("A calibration run is already in progress", exception.getMessage());
    }
}