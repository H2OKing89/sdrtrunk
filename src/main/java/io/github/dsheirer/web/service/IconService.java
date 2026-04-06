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
import io.github.dsheirer.properties.SystemProperties;
import io.github.dsheirer.web.FxThreadHelper;
import io.github.dsheirer.web.dto.IconDTO;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Locale;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;

/**
 * Service facade over {@link IconModel}.
 */
public class IconService
{
    private static final String CLASSPATH_ICON_PREFIX = "images";
    private static final Pattern UNSAFE_FILE_STEM = Pattern.compile("[^A-Za-z0-9._-]+");
    private static final Set<String> SUPPORTED_EXTENSIONS = Set.of("png", "jpg", "jpeg", "gif");

    private final IconModel mIconModel;
    private final Path mManagedIconDirectory;

    public IconService(IconModel iconModel)
    {
        this(iconModel, SystemProperties.getInstance().getApplicationFolder("settings").resolve("icons"));
    }

    IconService(IconModel iconModel, Path managedIconDirectory)
    {
        mIconModel = iconModel;
        mManagedIconDirectory = managedIconDirectory.toAbsolutePath().normalize();
    }

    // ── Reads ─────────────────────────────────────────────────────────────────

    /** Returns all icons registered in the icon model. */
    public List<IconDTO> getAllIcons()
    {
        return List.copyOf(mIconModel.iconsProperty())
                .stream()
                .map(this::toDTO)
                .toList();
    }

    /** Returns the current default icon. */
    public Optional<IconDTO> getDefaultIcon()
    {
        Icon icon = mIconModel.getDefaultIcon();
        return icon == null ? Optional.empty() : Optional.of(toDTO(icon));
    }

    /** Returns the icon image content for preview/download. */
    public IconImage getIconImage(String name) throws IOException
    {
        return readIconImage(findByName(name));
    }

    // ── Writes ────────────────────────────────────────────────────────────────

    /**
     * Creates a new custom icon backed by a managed on-disk image file.
     */
    public IconDTO createIcon(String name, String originalFileName, byte[] imageBytes,
                              boolean setAsDefault) throws IOException
    {
        String normalizedName = normalizeName(name);
        ensureNameAvailable(normalizedName, null);

        Path storedPath = writeManagedIconFile(normalizedName, originalFileName, imageBytes);
        Icon icon = new Icon(normalizedName, storedPath.toString());

        try
        {
            FxThreadHelper.runAndWait(() ->
            {
                mIconModel.addIcon(icon);

                if(setAsDefault)
                {
                    mIconModel.setDefaultIcon(icon);
                }
            });
        }
        catch(Exception e)
        {
            Files.deleteIfExists(storedPath);
            throw e;
        }

        return toDTO(icon);
    }

    /**
     * Updates a custom icon's display name and/or replaces the managed image file.
     */
    public IconDTO updateIcon(String currentName, String newName, String originalFileName,
                              byte[] imageBytes) throws IOException
    {
        Icon icon = findByName(currentName);
        ensureEditable(icon, currentName);

        String normalizedName = normalizeName(newName == null || newName.isBlank() ? currentName : newName);
        ensureNameAvailable(normalizedName, icon);

        Path previousManagedPath = resolveManagedIconPath(icon.getPath());
        Path updatedPath = null;

        if(imageBytes != null && imageBytes.length > 0)
        {
            updatedPath = writeManagedIconFile(normalizedName, originalFileName, imageBytes);
        }

        Path finalUpdatedPath = updatedPath;
        AtomicReference<IconDTO> updatedDto = new AtomicReference<>();
        try
        {
            FxThreadHelper.runAndWait(() ->
            {
                icon.setName(normalizedName);

                if(finalUpdatedPath != null)
                {
                    icon.setPath(finalUpdatedPath.toString());
                }

                updatedDto.set(toDTO(icon));
            });
        }
        catch(RuntimeException e)
        {
            if(finalUpdatedPath != null)
            {
                try
                {
                    deleteManagedFile(finalUpdatedPath);
                }
                catch(RuntimeException cleanupFailure)
                {
                    e.addSuppressed(cleanupFailure);
                }
            }

            throw e;
        }

        if(previousManagedPath != null && finalUpdatedPath != null && !previousManagedPath.equals(finalUpdatedPath))
        {
            deleteManagedFile(previousManagedPath);
        }

        return updatedDto.get();
    }

    /**
     * Sets the default icon by name.
     *
     * @param name icon name to set as default
     * @throws NoSuchElementException if no icon with that name is registered
     */
    public IconDTO setDefaultIcon(String name)
    {
        Icon icon = findByName(name);
        FxThreadHelper.runAndWait(() ->
        {
            mIconModel.setDefaultIcon(icon);

            if(mIconModel.getDefaultIcon() != icon)
            {
                throw new IllegalStateException("Failed to set default icon: " + name);
            }
        });

        return toDTO(icon);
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

        Path managedIconPath = resolveManagedIconPath(icon.getPath());

        FxThreadHelper.runAndWait(() ->
                mIconModel.removeIcon(icon));

        deleteManagedFile(managedIconPath);
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private String normalizeName(String name)
    {
        if(name == null || name.isBlank())
        {
            throw new IllegalArgumentException("name must not be blank");
        }

        return name.trim();
    }

    private void ensureNameAvailable(String name, Icon current)
    {
        for(Icon icon : List.copyOf(mIconModel.iconsProperty()))
        {
            if(icon != current && name.equals(icon.getName()))
            {
                throw new IllegalArgumentException("An icon with that name already exists: " + name);
            }
        }
    }

    private void ensureEditable(Icon icon, String name)
    {
        if(icon.getStandardIcon())
        {
            throw new IllegalArgumentException("Cannot edit a standard/built-in icon: " + name);
        }
    }

    private Path writeManagedIconFile(String iconName, String originalFileName,
                                      byte[] imageBytes) throws IOException
    {
        if(imageBytes == null || imageBytes.length == 0)
        {
            throw new IllegalArgumentException("An icon image file is required");
        }

        String extension = resolveExtension(originalFileName);
        Files.createDirectories(mManagedIconDirectory);

        Path destination = mManagedIconDirectory.resolve(buildManagedFileName(iconName, extension))
                .toAbsolutePath()
                .normalize();

        if(!destination.startsWith(mManagedIconDirectory))
        {
            throw new IllegalArgumentException("Invalid icon storage path");
        }

        Files.write(destination, imageBytes, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING,
                StandardOpenOption.WRITE);
        return destination;
    }

    private String resolveExtension(String originalFileName)
    {
        if(originalFileName == null || originalFileName.isBlank())
        {
            throw new IllegalArgumentException("Icon file must include a supported extension");
        }

        int dot = originalFileName.lastIndexOf('.');
        if(dot < 0 || dot == originalFileName.length() - 1)
        {
            throw new IllegalArgumentException("Icon file must include a supported extension");
        }

        String extension = originalFileName.substring(dot + 1).toLowerCase(Locale.ROOT);

        if(!SUPPORTED_EXTENSIONS.contains(extension))
        {
            throw new IllegalArgumentException("Unsupported icon file type: " + extension);
        }

        return extension;
    }

    private String buildManagedFileName(String iconName, String extension)
    {
        String stem = UNSAFE_FILE_STEM.matcher(iconName.trim()).replaceAll("_");

        if(stem.isBlank())
        {
            stem = "icon";
        }

        return stem + "-" + UUID.randomUUID() + "." + extension;
    }

    private Path resolveManagedIconPath(String iconPath)
    {
        if(iconPath == null || iconPath.isBlank())
        {
            return null;
        }

        try
        {
            Path path = Path.of(iconPath).toAbsolutePath().normalize();
            return path.startsWith(mManagedIconDirectory) ? path : null;
        }
        catch(InvalidPathException e)
        {
            return null;
        }
    }

    private void deleteManagedFile(Path path)
    {
        if(path == null)
        {
            return;
        }

        try
        {
            Files.deleteIfExists(path);
        }
        catch(IOException e)
        {
            throw new IllegalStateException("Failed to delete icon file: " + path, e);
        }
    }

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

    private IconImage readIconImage(Icon icon) throws IOException
    {
        String path = icon.getPath();

        if(path == null || path.isBlank())
        {
            throw new NoSuchElementException("Icon has no image path: " + icon.getName());
        }

        if(isClasspathIconPath(path))
        {
            String resourcePath = path.startsWith("/") ? path : "/" + path;

            try(InputStream inputStream = Icon.class.getResourceAsStream(resourcePath))
            {
                if(inputStream == null)
                {
                    throw new NoSuchElementException("Icon resource not found: " + icon.getName());
                }

                return new IconImage(resolveContentType(resourcePath), inputStream.readAllBytes());
            }
        }

        Path filePath = resolveManagedIconPath(path);

        if(filePath == null)
        {
            throw new NoSuchElementException("Icon not contained in managed directory: " + icon.getName());
        }

        if(!Files.exists(filePath))
        {
            throw new NoSuchElementException("Icon file not found: " + filePath);
        }

        return new IconImage(resolveContentType(filePath.toString()), Files.readAllBytes(filePath));
    }

    private static boolean isClasspathIconPath(String path)
    {
        return path.startsWith(CLASSPATH_ICON_PREFIX) || path.startsWith("/" + CLASSPATH_ICON_PREFIX);
    }

    private String resolveContentType(String path)
    {
        String lower = path.toLowerCase(Locale.ROOT);

        if(lower.endsWith(".png"))
        {
            return "image/png";
        }
        if(lower.endsWith(".gif"))
        {
            return "image/gif";
        }
        if(lower.endsWith(".jpg") || lower.endsWith(".jpeg"))
        {
            return "image/jpeg";
        }

        return "application/octet-stream";
    }

    // ── Mapping ───────────────────────────────────────────────────────────────

    private IconDTO toDTO(Icon icon)
    {
        return new IconDTO(
                requireIconField(icon, icon.getName(), "name"),
                requireIconField(icon, icon.getPath(), "path"),
                icon.getDefaultIcon(),
                icon.getStandardIcon());
    }

    private static String requireIconField(Icon icon, String value, String fieldName)
    {
        if(value == null)
        {
            throw new IllegalStateException("Icon field '" + fieldName + "' must not be null for icon: "
                    + String.valueOf(icon.getName()));
        }

        return value;
    }

    public record IconImage(String contentType, byte[] bytes)
    {
    }
}
