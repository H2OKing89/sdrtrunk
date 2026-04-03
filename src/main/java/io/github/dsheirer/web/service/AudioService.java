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
import java.util.Objects;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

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
                        d.getMixerInfo().getName(),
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
                active.getMixerInfo().getName(),
                active.toString(),
                true));
    }

    /**
     * Persists a new active audio output device by name.  The first device whose mixer name
     * equals {@code name} is selected; throws {@code 404} when no match is found.
     *
     * @param name mixer name as returned by {@link AudioDeviceDTO#getName()}
     * @return the newly activated device
     * @throws ResponseStatusException (404) when the name does not match any available device
     */
    public AudioDeviceDTO setActiveDevice(String name)
    {
        if(name == null || name.isBlank())
        {
            throw new IllegalArgumentException("Audio device name required");
        }

        AudioPlaybackDeviceDescriptor target = AudioPlaybackDeviceManager.getAudioPlaybackDevices()
                .stream()
                .filter(d -> d.getMixerInfo().getName().equals(name))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Audio device not found: " + name));

        mUserPreferences.getPlaybackPreference().setAudioPlaybackDevice(target);
        return new AudioDeviceDTO(target.getMixerInfo().getName(), target.toString(), true);
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private static boolean isDescriptorActive(AudioPlaybackDeviceDescriptor candidate,
                                               AudioPlaybackDeviceDescriptor active)
    {
        if(active == null)
        {
            return false;
        }
        return active.getMixerInfo().getName().equals(candidate.getMixerInfo().getName());
    }
}
