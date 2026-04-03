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

import io.github.dsheirer.audio.playback.AudioPlaybackDeviceDescriptor;
import io.github.dsheirer.audio.playback.AudioPlaybackDeviceManager;
import io.github.dsheirer.preference.UserPreferences;
import io.github.dsheirer.web.dto.AudioDeviceDTO;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import javax.sound.sampled.Mixer;

/**
 * Service facade for Java Sound audio output device enumeration and selection.
 *
 * <p>Device selection is persisted to {@link UserPreferences} and picked up automatically by
 * {@link io.github.dsheirer.audio.playback.AudioPlaybackManager} via the application event bus.
 */
public class AudioService
{
    private final UserPreferences mUserPreferences;

    public AudioService(UserPreferences userPreferences)
    {
        mUserPreferences = Objects.requireNonNull(userPreferences, "userPreferences");
    }

    /**
     * Returns all available Java Sound output devices, flagging the currently configured device
     * as active.
     */
    public List<AudioDeviceDTO> getDevices()
    {
        AudioPlaybackDeviceDescriptor active =
                mUserPreferences.getPlaybackPreference().getAudioPlaybackDevice();

        return AudioPlaybackDeviceManager.getAudioPlaybackDevices().stream()
                .map(d -> new AudioDeviceDTO(
                getDescriptorName(d),
                        d.toString(),
                        isDescriptorActive(d, active)))
                .toList();
    }

    /**
     * Returns the currently configured audio output device, or {@link Optional#empty()} when no
     * device has been configured.
     */
    public Optional<AudioDeviceDTO> getActiveDevice()
    {
        AudioPlaybackDeviceDescriptor active =
                mUserPreferences.getPlaybackPreference().getAudioPlaybackDevice();

        if(active == null)
        {
            return Optional.empty();
        }

        return Optional.of(new AudioDeviceDTO(
            getDescriptorName(active),
                active.toString(),
                true));
    }

    /**
     * Persists a new active audio output device by name.  The first device whose mixer name
     * equals {@code name} is selected; throws {@code 404} when no match is found.
     *
     * @param name mixer name as returned by {@link AudioDeviceDTO#getName()}
     * @return the newly activated device
     * @throws NoSuchElementException when the name does not match any available device
     */
    public AudioDeviceDTO setActiveDevice(String name)
    {
        if(name == null || name.isBlank())
        {
            throw new IllegalArgumentException("Audio device name required");
        }

        AudioPlaybackDeviceDescriptor target = AudioPlaybackDeviceManager.getAudioPlaybackDevices()
                .stream()
            .filter(d -> getDescriptorName(d).equals(name))
                .findFirst()
                .orElseThrow(() -> new NoSuchElementException("Audio device not found: " + name));

        mUserPreferences.getPlaybackPreference().setAudioPlaybackDevice(target);
        return new AudioDeviceDTO(getDescriptorName(target), target.toString(), true);
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private static boolean isDescriptorActive(AudioPlaybackDeviceDescriptor candidate,
                                               AudioPlaybackDeviceDescriptor active)
    {
        if(active == null)
        {
            return false;
        }
        return getDescriptorName(active).equals(getDescriptorName(candidate));
    }

    private static String getDescriptorName(AudioPlaybackDeviceDescriptor descriptor)
    {
        Mixer.Info mixerInfo = descriptor.getMixerInfo();
        if(mixerInfo != null && mixerInfo.getName() != null && !mixerInfo.getName().isBlank())
        {
            return mixerInfo.getName();
        }

        return descriptor.toString();
    }
}
