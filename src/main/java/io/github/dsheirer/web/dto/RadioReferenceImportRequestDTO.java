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

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/**
 * RadioReference import request.
 */
public class RadioReferenceImportRequestDTO
{
    private Integer mCountryId;
    private Integer mStateId;
    private Integer mCountyId;
    @NotNull
    private Integer mSystemId;
    @NotBlank
    private String mAliasListName;
    private List<Integer> mSiteIds;
    private List<Integer> mTalkgroupIds;
    private Boolean mImportChannels;
    private Boolean mImportTalkgroups;
    private String mChannelMode;
    private String mChannelGrouping;
    private Boolean mMarkEncryptedTalkgroupsDoNotMonitor;

    public Integer getCountryId()
    {
        return mCountryId;
    }

    public void setCountryId(Integer countryId)
    {
        mCountryId = countryId;
    }

    public Integer getStateId()
    {
        return mStateId;
    }

    public void setStateId(Integer stateId)
    {
        mStateId = stateId;
    }

    public Integer getCountyId()
    {
        return mCountyId;
    }

    public void setCountyId(Integer countyId)
    {
        mCountyId = countyId;
    }

    public Integer getSystemId()
    {
        return mSystemId;
    }

    public void setSystemId(Integer systemId)
    {
        mSystemId = systemId;
    }

    public String getAliasListName()
    {
        return mAliasListName;
    }

    public void setAliasListName(String aliasListName)
    {
        mAliasListName = aliasListName;
    }

    public List<Integer> getSiteIds()
    {
        return mSiteIds;
    }

    public void setSiteIds(List<Integer> siteIds)
    {
        mSiteIds = siteIds;
    }

    public List<Integer> getTalkgroupIds()
    {
        return mTalkgroupIds;
    }

    public void setTalkgroupIds(List<Integer> talkgroupIds)
    {
        mTalkgroupIds = talkgroupIds;
    }

    public Boolean getImportChannels()
    {
        return mImportChannels;
    }

    public void setImportChannels(Boolean importChannels)
    {
        mImportChannels = importChannels;
    }

    public Boolean getImportTalkgroups()
    {
        return mImportTalkgroups;
    }

    public void setImportTalkgroups(Boolean importTalkgroups)
    {
        mImportTalkgroups = importTalkgroups;
    }

    public String getChannelMode()
    {
        return mChannelMode;
    }

    public void setChannelMode(String channelMode)
    {
        mChannelMode = channelMode;
    }

    public String getChannelGrouping()
    {
        return mChannelGrouping;
    }

    public void setChannelGrouping(String channelGrouping)
    {
        mChannelGrouping = channelGrouping;
    }

    public Boolean getMarkEncryptedTalkgroupsDoNotMonitor()
    {
        return mMarkEncryptedTalkgroupsDoNotMonitor;
    }

    public void setMarkEncryptedTalkgroupsDoNotMonitor(Boolean markEncryptedTalkgroupsDoNotMonitor)
    {
        mMarkEncryptedTalkgroupsDoNotMonitor = markEncryptedTalkgroupsDoNotMonitor;
    }
}