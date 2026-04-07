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

import io.github.dsheirer.alias.action.AliasActionType;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import java.util.Locale;

/**
 * Discriminated-union representation of a single {@link io.github.dsheirer.alias.action.AliasAction}.
 *
 * <p>The {@code type} field is always present and corresponds to
 * {@link io.github.dsheirer.alias.action.AliasActionType#name()}.
 *
 * <table>
 *   <tr><th>type</th><th>populated fields</th></tr>
 *   <tr><td>BEEP</td><td>(none beyond type)</td></tr>
 *   <tr><td>CLIP</td><td>path</td></tr>
 *   <tr><td>SCRIPT</td><td>script</td></tr>
 * </table>
 */
public class AliasActionDTO
{
    @NotBlank(message = "type is required")
    private String type;
    private String path;
    private String script;

    public AliasActionDTO()
    {
    }

    public String getType() { return type; }
    public void setType(String type) { this.type = type; }

    public String getPath() { return path; }
    public void setPath(String path) { this.path = path; }

    public String getScript() { return script; }
    public void setScript(String script) { this.script = script; }

    @AssertTrue(message = "path is required when type=CLIP; script is required when type=SCRIPT")
    public boolean isValidForType()
    {
        if(type == null || type.isBlank())
        {
            return true;
        }

        String normalizedType = type.trim().toUpperCase(Locale.ROOT);
        AliasActionType actionType;

        try
        {
            actionType = AliasActionType.valueOf(normalizedType);
        }
        catch(IllegalArgumentException e)
        {
            return false;
        }

        if(actionType == AliasActionType.CLIP)
        {
            return path != null && !path.isBlank();
        }

        if(actionType == AliasActionType.SCRIPT)
        {
            return script != null && !script.isBlank();
        }

        return true;
    }
}
