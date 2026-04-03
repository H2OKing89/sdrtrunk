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

import io.github.dsheirer.icon.Icon;
import io.github.dsheirer.icon.IconModel;
import io.github.dsheirer.web.FxThreadHelper;
import io.github.dsheirer.web.dto.IconDTO;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Service facade over {@link IconModel}.
 */
public class IconService
{
    private final IconModel mIconModel;

    public IconService(IconModel iconModel)
    {
        mIconModel = iconModel;
    }

    // ── Reads ─────────────────────────────────────────────────────────────────

    /** Returns all icons registered in the icon model. */
    public List<IconDTO> getAllIcons()
    {
        return List.copyOf(mIconModel.iconsProperty())
                .stream()
                .map(this::toDTO)
                .collect(Collectors.toList());
    }

    /** Returns the current default icon. */
    public Optional<IconDTO> getDefaultIcon()
    {
        Icon icon = mIconModel.getDefaultIcon();
        return icon == null ? Optional.empty() : Optional.of(toDTO(icon));
    }

    // ── Writes ────────────────────────────────────────────────────────────────

    /**
     * Sets the default icon by name.
     *
     * @param name icon name to set as default
     * @throws NoSuchElementException if no icon with that name is registered
     */
    public IconDTO setDefaultIcon(String name)
    {
        Icon icon = findByName(name);
        FxThreadHelper.runOnFxThread(() -> mIconModel.setDefaultIcon(icon));

        Icon defaultIcon = mIconModel.getDefaultIcon();
        if(defaultIcon != icon)
        {
            throw new IllegalStateException("Failed to set default icon: " + name);
        }

        return toDTO(defaultIcon);
    }

    /**
     * Removes a non-standard, non-default icon by name.
     *
     * @param name icon name to remove
     * @throws NoSuchElementException   if no icon with that name is registered
     * @throws IllegalArgumentException if the icon is standard or is the current default
     */
    public void deleteIcon(String name)
    {
        Icon icon = findByName(name);

        if(icon.getStandardIcon())
        {
            throw new IllegalArgumentException("Cannot delete a standard/built-in icon: " + name);
        }
        if(icon.getDefaultIcon())
        {
            throw new IllegalArgumentException("Cannot delete the current default icon: " + name);
        }

        FxThreadHelper.runOnFxThread(() ->
                mIconModel.removeIcon(icon));
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private Icon findByName(String name)
    {
        if(name == null || name.isBlank())
        {
            throw new IllegalArgumentException("name must not be blank");
        }
        return List.copyOf(mIconModel.iconsProperty())
                .stream()
                .filter(i -> name.equals(i.getName()))
                .findFirst()
                .orElseThrow(() -> new NoSuchElementException("Icon not found: " + name));
    }

    // ── Mapping ───────────────────────────────────────────────────────────────

    private IconDTO toDTO(Icon icon)
    {
        return new IconDTO(icon.getName(), icon.getPath(), icon.getDefaultIcon(), icon.getStandardIcon());
    }
}
