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

import io.github.dsheirer.preference.UserPreferences;
import io.github.dsheirer.preference.calibration.VectorCalibrationPreference;
import io.github.dsheirer.util.ThreadPool;
import io.github.dsheirer.vector.calibrate.Calibration;
import io.github.dsheirer.vector.calibrate.CalibrationException;
import io.github.dsheirer.vector.calibrate.CalibrationManager;
import io.github.dsheirer.web.dto.CalibrationStatusDTO;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;

/**
 * Service facade for vector-calibration status, async calibration runs, and preference updates.
 * Progress updates are broadcast to {@code /topic/calibration/status} via STOMP.
 */
public class CalibrationService
{
    private static final Logger mLog = LoggerFactory.getLogger(CalibrationService.class);
    private static final String CALIBRATION_STATUS_TOPIC = "/topic/calibration/status";

    private final UserPreferences mUserPreferences;
    private final AtomicBoolean mRunning = new AtomicBoolean(false);
    private volatile String mCurrentCalibration = null;
    private int mCompletedCount = 0;
    private int mTotalPending = 0;

    public CalibrationService(UserPreferences userPreferences)
    {
        mUserPreferences = Objects.requireNonNull(userPreferences, "userPreferences must not be null");
    }

    /**
     * Returns a snapshot of the current calibration state.
     */
    public CalibrationStatusDTO getStatus()
    {
        CalibrationManager manager = CalibrationManager.getInstance(mUserPreferences);
        VectorCalibrationPreference pref = mUserPreferences.getVectorCalibrationPreference();
        int pendingCount = manager.getUncalibrated().size();
        int totalCount = manager.getCalibrationTypes().size();
        boolean running = mRunning.get();
        int percentComplete = 0;
        int completed;
        int total;
        synchronized(this)
        {
            completed = mCompletedCount;
            total = mTotalPending;
        }
        if(running && total > 0)
        {
            percentComplete = (int)Math.round(100.0 * completed / total);
        }
        return new CalibrationStatusDTO(pref.isVectorEnabled(), pref.isHideCalibrationDialog(), running,
                pendingCount, totalCount, mCurrentCalibration, percentComplete);
    }

    /**
     * Starts an asynchronous calibration run.  Only one run may be active at a time.
     * Progress snapshots are broadcast to {@code /topic/calibration/status} via {@code messaging}.
     *
     * @param messaging STOMP template for progress updates
     * @throws IllegalStateException if a calibration run is already in progress
     */
    public void startCalibration(SimpMessagingTemplate messaging)
    {
        if(!mRunning.compareAndSet(false, true))
        {
            throw new IllegalStateException("A calibration run is already in progress");
        }

        mCurrentCalibration = null;
        synchronized(this)
        {
            mCompletedCount = 0;
            mTotalPending = 0;
        }

        ThreadPool.CACHED.execute(() ->
        {
            try
            {
                CalibrationManager manager = CalibrationManager.getInstance(mUserPreferences);
                List<Calibration> pending = manager.getUncalibrated();
                synchronized(CalibrationService.this)
                {
                    mTotalPending = pending.size();
                }

                for(Calibration calibration : pending)
                {
                    mCurrentCalibration = calibration.getType().toString();
                    publish(messaging);

                    try
                    {
                        calibration.calibrate();
                    }
                    catch(CalibrationException ce)
                    {
                        mLog.error("Calibration error for {}", calibration.getType(), ce);
                    }

                    synchronized(CalibrationService.this)
                    {
                        mCompletedCount++;
                    }
                    publish(messaging);
                }
            }
            catch(Throwable t)
            {
                mLog.error("Unexpected error during calibration run", t);
            }
            finally
            {
                mRunning.set(false);
                mCurrentCalibration = null;
                publish(messaging);
            }
        });
    }

    /**
     * Resets all calibrations to uncalibrated state.
     *
     * @return updated status snapshot
     */
    public CalibrationStatusDTO resetCalibrations()
    {
        if(mRunning.get())
        {
            throw new IllegalStateException("A calibration run is already in progress");
        }

        CalibrationManager.getInstance(mUserPreferences).reset();
        return getStatus();
    }

    /**
     * Enables or disables SIMD vector operations.
     *
     * @param enabled {@code true} to enable vector operations
     * @return updated status snapshot
     */
    public CalibrationStatusDTO setVectorEnabled(boolean enabled)
    {
        mUserPreferences.getVectorCalibrationPreference().setVectorEnabled(enabled);
        return getStatus();
    }

    /**
     * Sets the hide-calibration-dialog preference.
     *
     * @param hide {@code true} to suppress the calibration dialog
     * @return updated status snapshot
     */
    public CalibrationStatusDTO setHideDialog(boolean hide)
    {
        mUserPreferences.getVectorCalibrationPreference().setHideCalibrationDialog(hide);
        return getStatus();
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private void publish(SimpMessagingTemplate messaging)
    {
        if(messaging != null)
        {
            messaging.convertAndSend(CALIBRATION_STATUS_TOPIC, getStatus());
        }
    }
}
