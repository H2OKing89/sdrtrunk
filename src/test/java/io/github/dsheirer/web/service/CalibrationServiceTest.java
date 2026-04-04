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
import io.github.dsheirer.util.ThreadPool;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;

class CalibrationServiceTest
{
    @Test
    void resetCalibrations_rejectsWhileRunIsActive()
    {
        CalibrationService service = new CalibrationService(mock(UserPreferences.class));
        service.setRunningForTest(true);

        IllegalStateException exception = assertThrows(IllegalStateException.class, service::resetCalibrations);

        assertEquals("A calibration run is already in progress", exception.getMessage());
    }

    @Test
    @ResourceLock("io.github.dsheirer.util.ThreadPool#CACHED")
    void startCalibration_resetsStateWhenExecutorRejects() throws Exception
    {
        CalibrationService service = new CalibrationService(mock(UserPreferences.class));
        ExecutorService originalExecutor = ThreadPool.CACHED;
        ExecutorService rejectingExecutor = mock(ExecutorService.class);
        doThrow(new RejectedExecutionException("reject")).when(rejectingExecutor).execute(any(Runnable.class));
        ThreadPool.CACHED = rejectingExecutor;

        try
        {
            assertThrows(RejectedExecutionException.class, () -> service.startCalibration(null));
            assertFalse(service.isRunningForTest());
        }
        finally
        {
            ThreadPool.CACHED = originalExecutor;
        }
    }
}