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
 * JMBE library status returned by {@code GET /api/v1/jmbe} and pushed via {@code /topic/jmbe/status}.
 *
 * <p>{@link #toString()} intentionally omits {@code buildLog} because it may be large.
 * Use {@link #toDebugString()} when full build-log visibility is needed.
 */
public class JmbeStatusDTO
{
    private boolean installed;
    private String version;
    private String libraryPath;
    private boolean building;
    private int buildProgress;
    private String buildLog;
    private String buildError;
    private String latestVersion;

    public JmbeStatusDTO() {}

    public JmbeStatusDTO(boolean installed, String libraryPath)
    {
        this.installed = installed;
        this.libraryPath = libraryPath;
    }

    public boolean isInstalled() { return installed; }
    public String getVersion() { return version; }
    public String getLibraryPath() { return libraryPath; }
    public boolean isBuilding() { return building; }
    public int getBuildProgress() { return buildProgress; }
    public String getBuildLog() { return buildLog; }
    public String getBuildError() { return buildError; }
    public String getLatestVersion() { return latestVersion; }

    public void setInstalled(boolean installed) { this.installed = installed; }
    public void setVersion(String version) { this.version = version; }
    public void setLibraryPath(String libraryPath) { this.libraryPath = libraryPath; }
    public void setBuilding(boolean building) { this.building = building; }
    public void setBuildProgress(int buildProgress) { this.buildProgress = buildProgress; }
    public void setBuildLog(String buildLog) { this.buildLog = buildLog; }
    public void setBuildError(String buildError) { this.buildError = buildError; }
    public void setLatestVersion(String latestVersion) { this.latestVersion = latestVersion; }

    @Override
    public String toString()
    {
        return "JmbeStatusDTO{" +
                "installed=" + installed +
            ", version='" + version + '\'' +
                ", libraryPath='" + libraryPath + '\'' +
                ", building=" + building +
                ", buildProgress=" + buildProgress +
                ", buildError='" + buildError + '\'' +
                ", latestVersion='" + latestVersion + '\'' +
                '}';
    }

    public String toDebugString()
    {
        return "JmbeStatusDTO{" +
                "installed=" + installed +
            ", version='" + version + '\'' +
                ", libraryPath='" + libraryPath + '\'' +
                ", building=" + building +
                ", buildProgress=" + buildProgress +
                ", buildLog='" + buildLog + '\'' +
                ", buildError='" + buildError + '\'' +
                ", latestVersion='" + latestVersion + '\'' +
                '}';
    }
}
