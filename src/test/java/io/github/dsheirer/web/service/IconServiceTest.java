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
import io.github.dsheirer.web.dto.IconDTO;
import javafx.collections.FXCollections;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class IconServiceTest
{
    @Test
    void getAllIcons_returnsEmptyImmutableSnapshot()
    {
        IconModel iconModel = mock(IconModel.class);
        when(iconModel.iconsProperty()).thenReturn(FXCollections.observableArrayList());

        IconService service = new IconService(iconModel);

        java.util.List<IconDTO> icons = service.getAllIcons();

        assertEquals(0, icons.size());
        assertThrows(UnsupportedOperationException.class,
                () -> icons.add(new IconDTO("Fire", "/icons/fire.png", false, false)));
    }

    @Test
    void getAllIcons_returnsImmutableSnapshot()
    {
        IconModel iconModel = mock(IconModel.class);
        Icon icon = new Icon("Police", "/icons/police.png");
        when(iconModel.iconsProperty()).thenReturn(FXCollections.observableArrayList(icon));

        IconService service = new IconService(iconModel);

        java.util.List<IconDTO> icons = service.getAllIcons();

        assertEquals(1, icons.size());
        assertEquals("Police", icons.get(0).name());
        assertEquals("/icons/police.png", icons.get(0).path());
        assertFalse(icons.get(0).defaultIcon());
        assertFalse(icons.get(0).standardIcon());
        assertThrows(UnsupportedOperationException.class, () -> icons.add(new IconDTO("Fire", "/icons/fire.png", false, false)));
    }

    @Test
    void getAllIcons_preservesOrderingForMultipleIconsAndReturnsImmutableSnapshot()
    {
        IconModel iconModel = mock(IconModel.class);
        Icon police = new Icon("Police", "/icons/police.png");
        Icon fire = new Icon("Fire", "/icons/fire.png");
        when(iconModel.iconsProperty()).thenReturn(FXCollections.observableArrayList(police, fire));

        IconService service = new IconService(iconModel);

        java.util.List<IconDTO> icons = service.getAllIcons();

        assertEquals(2, icons.size());
        assertEquals("Police", icons.get(0).name());
        assertEquals("Fire", icons.get(1).name());
        assertThrows(UnsupportedOperationException.class, () -> icons.remove(0));
    }
}