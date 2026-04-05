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
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.concurrent.atomic.AtomicReference;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class IconServiceTest
{
    @TempDir
    Path mTempDir;

    @BeforeEach
    void enableHeadless()
    {
        FxThreadHelper.setHeadless(true);
    }

    @AfterEach
    void disableHeadless()
    {
        FxThreadHelper.setHeadless(false);
    }

    @Test
    void getAllIcons_returnsEmptyImmutableSnapshot()
    {
        ObservableList<Icon> icons = FXCollections.observableArrayList();
        IconModel iconModel = createMockIconModel(icons, new AtomicReference<>());

        IconService service = new IconService(iconModel);

        List<IconDTO> dtos = service.getAllIcons();

        assertEquals(0, dtos.size());
        assertThrows(UnsupportedOperationException.class,
                () -> dtos.add(new IconDTO("Fire", "/icons/fire.png", false, false)));
    }

    @Test
    void getAllIcons_returnsImmutableSnapshot()
    {
        Icon icon = new Icon("Police", "/icons/police.png");
        ObservableList<Icon> icons = FXCollections.observableArrayList(icon);
        IconModel iconModel = createMockIconModel(icons, new AtomicReference<>());

        IconService service = new IconService(iconModel);

        List<IconDTO> dtos = service.getAllIcons();

        assertEquals(1, dtos.size());
        assertEquals("Police", dtos.get(0).name());
        assertEquals("/icons/police.png", dtos.get(0).path());
        assertFalse(dtos.get(0).defaultIcon());
        assertFalse(dtos.get(0).standardIcon());
        assertThrows(UnsupportedOperationException.class,
                () -> dtos.add(new IconDTO("Fire", "/icons/fire.png", false, false)));
    }

    @Test
    void getAllIcons_preservesOrderingForMultipleIconsAndReturnsImmutableSnapshot()
    {
        Icon police = new Icon("Police", "/icons/police.png");
        Icon fire = new Icon("Fire", "/icons/fire.png");
        ObservableList<Icon> icons = FXCollections.observableArrayList(police, fire);
        IconModel iconModel = createMockIconModel(icons, new AtomicReference<>());

        IconService service = new IconService(iconModel);

        List<IconDTO> dtos = service.getAllIcons();

        assertEquals(2, dtos.size());
        assertEquals("Police", dtos.get(0).name());
        assertEquals("Fire", dtos.get(1).name());
        assertThrows(UnsupportedOperationException.class, () -> dtos.remove(0));
    }

    @Test
    void createIcon_writesManagedFileAndAddsIcon() throws Exception
    {
        ObservableList<Icon> icons = FXCollections.observableArrayList();
        AtomicReference<Icon> defaultIcon = new AtomicReference<>();
        IconModel iconModel = createMockIconModel(icons, defaultIcon);
        Path managedDirectory = mTempDir.resolve("managed-icons");
        IconService service = new IconService(iconModel, managedDirectory);

        IconDTO created = service.createIcon("Fire Dispatch", "fire.png", new byte[] {1, 2, 3}, false);

        assertEquals("Fire Dispatch", created.name());
        assertEquals(1, icons.size());
        Path createdPath = Path.of(created.path());
        assertTrue(Files.exists(createdPath));
        assertTrue(createdPath.startsWith(managedDirectory.toAbsolutePath().normalize()));
    }

    @Test
    void createIcon_rejectsUnsupportedExtension()
    {
        ObservableList<Icon> icons = FXCollections.observableArrayList();
        IconModel iconModel = createMockIconModel(icons, new AtomicReference<>());
        IconService service = new IconService(iconModel, mTempDir.resolve("managed-icons"));

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.createIcon("Fire", "fire.exe", new byte[] {1}, false));

        assertEquals("Unsupported icon file type: exe", exception.getMessage());
    }

    @Test
    void updateIcon_renamesAndReplacesManagedFile() throws Exception
    {
        Path managedDirectory = Files.createDirectories(mTempDir.resolve("managed-icons"));
        Path oldPath = managedDirectory.resolve("old.png");
        Files.write(oldPath, new byte[] {9});

        Icon existing = new Icon("Fire", oldPath.toString());
        ObservableList<Icon> icons = FXCollections.observableArrayList(existing);
        IconModel iconModel = createMockIconModel(icons, new AtomicReference<>());
        IconService service = new IconService(iconModel, managedDirectory);

        IconDTO updated = service.updateIcon("Fire", "Rescue", "rescue.png", new byte[] {4, 5, 6});

        assertEquals("Rescue", updated.name());
        assertEquals("Rescue", existing.getName());
        Path updatedPath = Path.of(updated.path());
        assertTrue(Files.exists(updatedPath));
        assertFalse(Files.exists(oldPath));
    }

    @Test
    void deleteIcon_removesManagedFileAndModelEntry() throws Exception
    {
        Path managedDirectory = Files.createDirectories(mTempDir.resolve("managed-icons"));
        Path iconPath = managedDirectory.resolve("delete-me.png");
        Files.write(iconPath, new byte[] {7, 8});

        Icon existing = new Icon("DeleteMe", iconPath.toString());
        ObservableList<Icon> icons = FXCollections.observableArrayList(existing);
        IconModel iconModel = createMockIconModel(icons, new AtomicReference<>());
        IconService service = new IconService(iconModel, managedDirectory);

        service.deleteIcon("DeleteMe");

        assertTrue(icons.isEmpty());
        assertFalse(Files.exists(iconPath));
    }

    @Test
    void setDefaultIcon_setsRequestedIcon() throws Exception
    {
        Icon police = new Icon("Police", "images/police.png");
        Icon fire = new Icon("Fire", "images/fire_truck.png");
        ObservableList<Icon> icons = FXCollections.observableArrayList(police, fire);
        AtomicReference<Icon> defaultIcon = new AtomicReference<>(police);
        IconModel iconModel = createMockIconModel(icons, defaultIcon);
        IconService service = new IconService(iconModel, mTempDir.resolve("managed-icons"));

        IconDTO dto = service.setDefaultIcon("Fire");

        assertSame(fire, defaultIcon.get());
        assertEquals("Fire", dto.name());
    }

    @Test
    void setDefaultIcon_throwsWhenModelDoesNotReportSelectedIcon()
    {
        Icon fire = new Icon("Fire", "images/fire_truck.png");
        ObservableList<Icon> icons = FXCollections.observableArrayList(fire);
        IconModel iconModel = mock(IconModel.class);
        when(iconModel.iconsProperty()).thenReturn(icons);
        when(iconModel.getDefaultIcon()).thenReturn(null);

        IconService service = new IconService(iconModel, mTempDir.resolve("managed-icons"));

        assertThrows(IllegalStateException.class, () -> service.setDefaultIcon("Fire"));
    }

    @Test
    void getIconImage_readsClasspathResource() throws Exception
    {
        Icon classpathIcon = new Icon("NoIcon", "images/no_icon.png");
        ObservableList<Icon> icons = FXCollections.observableArrayList(classpathIcon);
        IconModel iconModel = createMockIconModel(icons, new AtomicReference<>());
        IconService service = new IconService(iconModel, mTempDir.resolve("managed-icons"));

        IconService.IconImage image = service.getIconImage("NoIcon");

        assertEquals("image/png", image.contentType());
        assertTrue(image.bytes().length > 0);
    }

    @Test
    void getIconImage_readsManagedFile() throws Exception
    {
        Path managedDirectory = Files.createDirectories(mTempDir.resolve("managed-icons"));
        Path iconPath = managedDirectory.resolve("local.png");
        byte[] bytes = new byte[] {11, 12, 13};
        Files.write(iconPath, bytes);

        Icon localIcon = new Icon("Local", iconPath.toString());
        ObservableList<Icon> icons = FXCollections.observableArrayList(localIcon);
        IconModel iconModel = createMockIconModel(icons, new AtomicReference<>());
        IconService service = new IconService(iconModel, managedDirectory);

        IconService.IconImage image = service.getIconImage("Local");

        assertEquals("image/png", image.contentType());
        assertArrayEquals(bytes, image.bytes());
    }

    @Test
    void getIconImage_rejectsPathOutsideManagedDirectory() throws Exception
    {
        Path managedDirectory = Files.createDirectories(mTempDir.resolve("managed-icons"));
        Path outsideFile = mTempDir.resolve("outside.png");
        Files.write(outsideFile, new byte[] {1, 2, 3});

        Icon outsideIcon = new Icon("Outside", outsideFile.toString());
        ObservableList<Icon> icons = FXCollections.observableArrayList(outsideIcon);
        IconModel iconModel = createMockIconModel(icons, new AtomicReference<>());
        IconService service = new IconService(iconModel, managedDirectory);

        assertThrows(NoSuchElementException.class, () -> service.getIconImage("Outside"));
    }

    private static IconModel createMockIconModel(ObservableList<Icon> icons, AtomicReference<Icon> defaultIcon)
    {
        IconModel iconModel = mock(IconModel.class);
        when(iconModel.iconsProperty()).thenReturn(icons);
        when(iconModel.getDefaultIcon()).thenAnswer(invocation -> defaultIcon.get());

        doAnswer(invocation -> {
            Icon icon = invocation.getArgument(0);
            if(icon != null && !icons.contains(icon))
            {
                icons.add(icon);
            }
            return null;
        }).when(iconModel).addIcon(any(Icon.class));

        doAnswer(invocation -> {
            Icon icon = invocation.getArgument(0);
            if(icon != null)
            {
                icons.remove(icon);
            }
            return null;
        }).when(iconModel).removeIcon(any(Icon.class));

        doAnswer(invocation -> {
            Icon icon = invocation.getArgument(0);
            defaultIcon.set(icon);
            return null;
        }).when(iconModel).setDefaultIcon(any(Icon.class));

        return iconModel;
    }
}