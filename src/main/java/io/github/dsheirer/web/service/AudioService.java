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
import io.github.dsheirer.eventbus.MyEventBus;
import io.github.dsheirer.gui.preference.playback.ToneFrequency;
import io.github.dsheirer.gui.preference.playback.ToneUtil;
import io.github.dsheirer.gui.preference.playback.ToneVolume;
import io.github.dsheirer.preference.UserPreferences;
import io.github.dsheirer.preference.playback.PlayTestAudioRequest;
import io.github.dsheirer.preference.playback.PlaybackPreference;
import io.github.dsheirer.web.dto.AudioDeviceDTO;
import java.util.List;
import java.util.Locale;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import javax.sound.sampled.Mixer;

/**
 * Service facade for Java Sound audio output device enumeration and selection.
 *
 * <p>Device selection is persisted to {@link UserPreferences} and picked up automatically by
 * {@link io.github.dsheirer.audio.playback.AudioPlaybackManager} via the application event bus.
 *
 * <p><b>Device descriptor ID stability:</b> descriptor IDs are derived from
 * {@link AudioPlaybackDeviceDescriptor#toString()} and are stable within a given JVM session
 * as long as the available audio hardware does not change. They are <em>not</em> guaranteed to
 * be stable across JVM restarts or when the system's audio hardware configuration changes.
 * Clients should re-query the device list after a restart rather than persisting raw IDs across
 * sessions.
 */
public class AudioService
{
    private enum TestToneType
    {
        PLAYBACK,
        START,
        DROP
    }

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
                getDescriptorId(d),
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
                getDescriptorId(active),
                getDescriptorName(active),
                active.toString(),
                true));
    }

    /**
     * Persists a new active audio output device by stable device identifier.
     *
     * <p>For backward compatibility, a unique legacy mixer-name match is still accepted.
     * If a mixer name maps to multiple devices, the request is rejected and callers must
     * disambiguate by submitting a full descriptor ID.
     *
    * @param deviceIdentifier stable descriptor ID (or a unique legacy mixer name)
     * @return the newly activated device
     * @throws NoSuchElementException when no available device matches the identifier
     */
    public AudioDeviceDTO setActiveDevice(String deviceIdentifier)
    {
        if(deviceIdentifier == null || deviceIdentifier.isBlank())
        {
            throw new IllegalArgumentException("Audio device identifier required");
        }

        List<AudioPlaybackDeviceDescriptor> devices = AudioPlaybackDeviceManager.getAudioPlaybackDevices();

        AudioPlaybackDeviceDescriptor target = devices
                .stream()
                .filter(d -> getDescriptorId(d).equals(deviceIdentifier))
                .findFirst()
                .orElseGet(() -> findByLegacyName(deviceIdentifier, devices));

        mUserPreferences.getPlaybackPreference().setAudioPlaybackDevice(target);
        return new AudioDeviceDTO(getDescriptorId(target), getDescriptorName(target), target.toString(), true);
    }

    /**
     * Plays a desktop-style audio test tone through the currently selected output device.
     *
     * @param tone string name of the requested tone type: PLAYBACK, START, or DROP
     * @param frequency optional tone frequency override for START/DROP
     * @param volume optional tone volume override for START/DROP
     */
    public void playTestTone(String tone, String frequency, String volume)
    {
        TestToneType toneType = parseEnum(TestToneType.class, tone, "tone");
        ToneFrequency requestedFrequency = parseOptionalEnum(ToneFrequency.class, frequency, "frequency");
        ToneVolume requestedVolume = parseOptionalEnum(ToneVolume.class, volume, "volume");
        PlaybackPreference playbackPreference = mUserPreferences.getPlaybackPreference();

        float[] audio = switch(toneType)
        {
            case PLAYBACK -> playbackPreference.getAudioPlaybackTestTone();
            case START -> ToneUtil.getTone(
                    requestedFrequency != null ? requestedFrequency : playbackPreference.getStartToneFrequency(),
                    requestedVolume != null ? requestedVolume : playbackPreference.getStartToneVolume(),
                    PlaybackPreference.TONE_LENGTH_SAMPLES * 3);
            case DROP -> ToneUtil.getTone(
                    requestedFrequency != null ? requestedFrequency : playbackPreference.getDropToneFrequency(),
                    requestedVolume != null ? requestedVolume : playbackPreference.getDropToneVolume(),
                    PlaybackPreference.TONE_LENGTH_SAMPLES * 3);
        };

        MyEventBus.getGlobalEventBus().post(new PlayTestAudioRequest(audio, PlayTestAudioRequest.ALL_CHANNELS));
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private static <E extends Enum<E>> E parseEnum(Class<E> type, String value, String fieldName)
    {
        String normalized = value == null ? null : value.trim().toUpperCase(Locale.ROOT);

        if(normalized == null || normalized.isEmpty())
        {
            throw new IllegalArgumentException("Audio test tone " + fieldName + " is required");
        }

        try
        {
            return Enum.valueOf(type, normalized);
        }
        catch(IllegalArgumentException e)
        {
            throw new IllegalArgumentException("Invalid audio test tone " + fieldName + ": " + value, e);
        }
    }

    private static <E extends Enum<E>> E parseOptionalEnum(Class<E> type, String value, String fieldName)
    {
        if(value == null || value.isBlank())
        {
            return null;
        }

        return parseEnum(type, value, fieldName);
    }

    private static boolean isDescriptorActive(AudioPlaybackDeviceDescriptor candidate,
                                               AudioPlaybackDeviceDescriptor active)
    {
        if(active == null)
        {
            return false;
        }
        return getDescriptorId(active).equals(getDescriptorId(candidate));
    }

    private static AudioPlaybackDeviceDescriptor findByLegacyName(String name,
                                                                  List<AudioPlaybackDeviceDescriptor> devices)
    {
        List<AudioPlaybackDeviceDescriptor> byName = devices.stream()
                .filter(d -> getDescriptorName(d).equals(name))
                .toList();

        if(byName.isEmpty())
        {
            throw new NoSuchElementException("Audio device not found: " + name);
        }

        if(byName.size() > 1)
        {
            String matchingIds = byName.stream()
                    .map(AudioService::getDescriptorId)
                    .collect(Collectors.joining(", "));
            throw new IllegalArgumentException("Audio device name '" + name +
                    "' is ambiguous; use one of these device IDs instead: " + matchingIds);
        }

        return byName.get(0);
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

    private static String getDescriptorId(AudioPlaybackDeviceDescriptor descriptor)
    {
        Mixer.Info mixerInfo = descriptor.getMixerInfo();
        String name = sanitizeIdentityPart(mixerInfo != null ? mixerInfo.getName() : null);
        String vendor = sanitizeIdentityPart(mixerInfo != null ? mixerInfo.getVendor() : null);
        String version = sanitizeIdentityPart(mixerInfo != null ? mixerInfo.getVersion() : null);
        int channels = descriptor.getAudioFormat() != null ? descriptor.getAudioFormat().getChannels() : -1;

        if("unknown".equals(name) && "unknown".equals(vendor) && "unknown".equals(version))
        {
            return name + "|" + vendor + "|" + version + "|" + channels + "|"
                    + Integer.toHexString(System.identityHashCode(descriptor));
        }

        return name + "|" + vendor + "|" + version + "|" + channels;
    }

    private static String sanitizeIdentityPart(String value)
    {
        if(value == null || value.isBlank())
        {
            return "unknown";
        }

        return value.trim().replace('|', '_');
    }
}
