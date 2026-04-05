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
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Request payload for assigning alias lists to a broadcast configuration.
 */
public class SetAliasListsRequest
{
    @NotNull(message = "aliasListNames is required")
    private List<@NotBlank(message = "aliasListNames entries must not be blank") String> mAliasListNames;

    public List<String> getAliasListNames()
    {
        return Collections.unmodifiableList(mAliasListNames);
    }

    public void setAliasListNames(List<String> aliasListNames)
    {
        if(aliasListNames == null)
        {
            throw new IllegalArgumentException("aliasListNames must not be null");
        }

        mAliasListNames = new ArrayList<>(aliasListNames);
    }
}