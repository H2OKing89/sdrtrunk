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

package io.github.dsheirer.web.dto;

/**
 * Snapshot of vector-calibration state returned by {@code GET /api/v1/calibration/status}
 * and pushed via {@code /topic/calibration/status} during a calibration run.
 */
public class CalibrationStatusDTO
{
    private boolean vectorEnabled;
    private boolean hideDialog;
    private boolean running;
    private int pendingCount;
    private int totalCount;
    private String currentCalibration;
    private int percentComplete;

    public CalibrationStatusDTO() {}

    public CalibrationStatusDTO(boolean vectorEnabled, boolean hideDialog, boolean running,
                                int pendingCount, int totalCount,
                                String currentCalibration, int percentComplete)
    {
        this.vectorEnabled = vectorEnabled;
        this.hideDialog = hideDialog;
        this.running = running;
        this.pendingCount = pendingCount;
        this.totalCount = totalCount;
        this.currentCalibration = currentCalibration;
        this.percentComplete = percentComplete;
    }

    public boolean isVectorEnabled() { return vectorEnabled; }
    public boolean isHideDialog() { return hideDialog; }
    public boolean isRunning() { return running; }
    public int getPendingCount() { return pendingCount; }
    public int getTotalCount() { return totalCount; }
    public String getCurrentCalibration() { return currentCalibration; }
    public int getPercentComplete() { return percentComplete; }

    public void setVectorEnabled(boolean vectorEnabled) { this.vectorEnabled = vectorEnabled; }
    public void setHideDialog(boolean hideDialog) { this.hideDialog = hideDialog; }
    public void setRunning(boolean running) { this.running = running; }
    public void setPendingCount(int pendingCount) { this.pendingCount = pendingCount; }
    public void setTotalCount(int totalCount) { this.totalCount = totalCount; }
    public void setCurrentCalibration(String currentCalibration) { this.currentCalibration = currentCalibration; }
    public void setPercentComplete(int percentComplete) { this.percentComplete = percentComplete; }

    @Override
    public String toString()
    {
        return "CalibrationStatusDTO{" +
                "vectorEnabled=" + vectorEnabled +
                ", hideDialog=" + hideDialog +
                ", running=" + running +
                ", pendingCount=" + pendingCount +
                ", totalCount=" + totalCount +
                ", currentCalibration='" + currentCalibration + '\'' +
                ", percentComplete=" + percentComplete +
                '}';
    }
}
