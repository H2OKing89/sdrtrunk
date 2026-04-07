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
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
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
    private final Executor mExecutor;
    private final Object mStateLock = new Object();
    private boolean mRunning = false;
    private String mCurrentCalibration = null;
    private int mSuccessCount = 0;
    private int mFailureCount = 0;
    private int mTotalPending = 0;

    public CalibrationService(UserPreferences userPreferences)
    {
        this(userPreferences, ThreadPool.CACHED);
    }

    /** Package-private constructor for testing; allows injecting a custom executor. */
    CalibrationService(UserPreferences userPreferences, Executor executor)
    {
        mUserPreferences = Objects.requireNonNull(userPreferences, "userPreferences must not be null");
        mExecutor = Objects.requireNonNull(executor, "executor must not be null");
    }

    /**
     * Returns a snapshot of the current calibration state.
     */
    public CalibrationStatusDTO getStatus()
    {
        VectorCalibrationPreference pref = mUserPreferences.getVectorCalibrationPreference();
        CalibrationProgressSnapshot snapshot;
        int pendingCount;
        int totalCount;

        synchronized(mStateLock)
        {
            CalibrationManager manager = CalibrationManager.getInstance(mUserPreferences);
            pendingCount = manager.getUncalibrated().size();
            totalCount = manager.getCalibrationTypes().size();
            snapshot = new CalibrationProgressSnapshot(mRunning, mCurrentCalibration,
                    mSuccessCount, mFailureCount, mTotalPending);
        }

        int percentComplete = computePercentComplete(snapshot);

        return new CalibrationStatusDTO(pref.isVectorEnabled(), pref.isHideCalibrationDialog(), snapshot.running(),
                pendingCount, totalCount, snapshot.currentCalibration(), percentComplete);
    }

    /**
     * Returns the calibration percent complete from the given snapshot,
     * or 0 when calibration is not running or there is nothing pending.
     */
    private int computePercentComplete(CalibrationProgressSnapshot snapshot)
    {
        if(snapshot.running() && snapshot.totalPending() > 0)
        {
            int processedCount = snapshot.successCount() + snapshot.failureCount();
            return (int)Math.round(100.0 * processedCount / snapshot.totalPending());
        }
        return 0;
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
        synchronized(mStateLock)
        {
            if(mRunning)
            {
                throw new IllegalStateException("A calibration run is already in progress");
            }

            mRunning = true;
            mCurrentCalibration = null;
            mSuccessCount = 0;
            mFailureCount = 0;
            mTotalPending = 0;
        }

        try
        {
            mExecutor.execute(() -> runCalibrationTask(messaging));
        }
        catch(RejectedExecutionException e)
        {
            synchronized(mStateLock)
            {
                mRunning = false;
                mCurrentCalibration = null;
                mSuccessCount = 0;
                mFailureCount = 0;
                mTotalPending = 0;
            }

            mLog.error("Calibration run rejected by executor", e);
            throw e;
        }
    }

    private void runCalibrationTask(SimpMessagingTemplate messaging)
    {
        try
        {
            CalibrationManager manager = CalibrationManager.getInstance(mUserPreferences);
            List<Calibration> pending = manager.getUncalibrated();

            synchronized(mStateLock)
            {
                mTotalPending = pending.size();
            }

            for(Calibration calibration : pending)
            {
                synchronized(mStateLock)
                {
                    mCurrentCalibration = calibration.getType().toString();
                }

                publish(messaging);

                try
                {
                    calibration.calibrate();

                    synchronized(mStateLock)
                    {
                        mSuccessCount++;
                    }
                }
                catch(CalibrationException ce)
                {
                    mLog.error("Calibration error for {}", calibration.getType(), ce);

                    synchronized(mStateLock)
                    {
                        mFailureCount++;
                    }
                }

                publish(messaging);
            }
        }
        catch(Exception e)
        {
            mLog.error("Unexpected exception during calibration run", e);
        }
        catch(Error err)
        {
            mLog.error("Unrecoverable error during calibration run", err);
            throw err;
        }
        finally
        {
            CalibrationProgressSnapshot finalSnapshot;

            synchronized(mStateLock)
            {
                // Capture the final counts before zeroing so the published
                // snapshot reflects actual results of this run.
                finalSnapshot = new CalibrationProgressSnapshot(false, null,
                        mSuccessCount, mFailureCount, mTotalPending);
                mRunning = false;
                mCurrentCalibration = null;
                mSuccessCount = 0;
                mFailureCount = 0;
                mTotalPending = 0;
            }

            publish(messaging, finalSnapshot);
        }
    }

    /**
     * Resets all calibrations to uncalibrated state.
     *
     * @return updated status snapshot
     */
    public CalibrationStatusDTO resetCalibrations()
    {
        synchronized(mStateLock)
        {
            if(mRunning)
            {
                throw new IllegalStateException("A calibration run is already in progress");
            }
        }

        CalibrationManager.getInstance(mUserPreferences).reset();

        return getStatus();
    }

    /**
     * Updates one or both calibration preferences atomically in a single call to avoid
     * partial-update races when both are supplied together.
     *
     * @param vectorEnabled {@code true}/{@code false} to change the vector-enabled preference,
     *                      or {@code null} to leave it unchanged
     * @param hideDialog    {@code true}/{@code false} to change the hide-dialog preference,
     *                      or {@code null} to leave it unchanged
     * @return updated status snapshot
     */
    public CalibrationStatusDTO updatePreferences(Boolean vectorEnabled, Boolean hideDialog)
    {
        var prefs = mUserPreferences.getVectorCalibrationPreference();
        if(vectorEnabled != null)
        {
            prefs.setVectorEnabled(vectorEnabled);
        }
        if(hideDialog != null)
        {
            prefs.setHideCalibrationDialog(hideDialog);
        }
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

    void setRunningForTest(boolean running)
    {
        synchronized(mStateLock)
        {
            mRunning = running;
        }
    }

    boolean isRunningForTest()
    {
        synchronized(mStateLock)
        {
            return mRunning;
        }
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private void publish(SimpMessagingTemplate messaging)
    {
        CalibrationProgressSnapshot snapshot;

        synchronized(mStateLock)
        {
            snapshot = new CalibrationProgressSnapshot(mRunning, mCurrentCalibration,
                    mSuccessCount, mFailureCount, mTotalPending);
        }

        publish(messaging, snapshot);
    }

    private void publish(SimpMessagingTemplate messaging, CalibrationProgressSnapshot snapshot)
    {
        if(messaging != null)
        {
            try
            {
                messaging.convertAndSend(CALIBRATION_STATUS_TOPIC, toStatus(snapshot));
            }
            catch(Exception e)
            {
                mLog.error("Failed to publish calibration status update", e);
            }
        }
    }

    private CalibrationStatusDTO toStatus(CalibrationProgressSnapshot snapshot)
    {
        CalibrationManager manager = CalibrationManager.getInstance(mUserPreferences);
        VectorCalibrationPreference pref = mUserPreferences.getVectorCalibrationPreference();
        int pendingCount = manager.getUncalibrated().size();
        int totalCount = manager.getCalibrationTypes().size();

        int percentComplete = computePercentComplete(snapshot);

        return new CalibrationStatusDTO(pref.isVectorEnabled(), pref.isHideCalibrationDialog(), snapshot.running(),
                pendingCount, totalCount, snapshot.currentCalibration(), percentComplete);
    }

    private record CalibrationProgressSnapshot(boolean running, String currentCalibration,
                                               int successCount, int failureCount, int totalPending)
    {
    }
}
