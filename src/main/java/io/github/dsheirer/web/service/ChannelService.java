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

import io.github.dsheirer.controller.channel.Channel;
import io.github.dsheirer.controller.channel.ChannelEvent;
import io.github.dsheirer.controller.channel.ChannelException;
import io.github.dsheirer.controller.channel.ChannelProcessingManager;
import io.github.dsheirer.message.MessageDirection;
import io.github.dsheirer.module.decode.DecoderType;
import io.github.dsheirer.module.decode.am.DecodeConfigAM;
import io.github.dsheirer.module.decode.analog.DecodeConfigAnalog;
import io.github.dsheirer.module.decode.config.AuxDecodeConfiguration;
import io.github.dsheirer.module.decode.config.DecodeConfiguration;
import io.github.dsheirer.module.decode.dmr.DecodeConfigDMR;
import io.github.dsheirer.module.decode.ltrnet.DecodeConfigLTRNet;
import io.github.dsheirer.module.decode.ltrstandard.DecodeConfigLTRStandard;
import io.github.dsheirer.module.decode.mpt1327.DecodeConfigMPT1327;
import io.github.dsheirer.module.decode.mpt1327.Sync;
import io.github.dsheirer.module.decode.nbfm.DecodeConfigNBFM;
import io.github.dsheirer.module.decode.p25.phase1.DecodeConfigP25Phase1;
import io.github.dsheirer.module.decode.p25.phase1.Modulation;
import io.github.dsheirer.module.decode.p25.phase2.DecodeConfigP25Phase2;
import io.github.dsheirer.module.decode.passport.DecodeConfigPassport;
import io.github.dsheirer.module.log.EventLogType;
import io.github.dsheirer.module.log.config.EventLogConfiguration;
import io.github.dsheirer.module.ProcessingChain;
import io.github.dsheirer.playlist.PlaylistManager;
import io.github.dsheirer.record.RecorderType;
import io.github.dsheirer.record.config.RecordConfiguration;
import io.github.dsheirer.source.config.SourceConfigTuner;
import io.github.dsheirer.source.config.SourceConfigTunerMultipleFrequency;
import io.github.dsheirer.web.FxThreadHelper;
import io.github.dsheirer.web.WebDtoMapper;
import io.github.dsheirer.web.dto.ChannelDTO;
import io.github.dsheirer.web.dto.ChannelTypeOptionsDTO;
import io.github.dsheirer.web.dto.DecodeEventDTO;
import io.github.dsheirer.web.dto.MessageHistoryDTO;
import io.github.dsheirer.web.dto.ChannelRequestDTO;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.EnumSet;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Service facade over {@link io.github.dsheirer.controller.channel.ChannelModel} and
 * {@link io.github.dsheirer.controller.channel.ChannelProcessingManager}.
 *
 * All access to the JavaFX-thread-affine {@code ObservableList} is done via a snapshot copy
 * ({@code new ArrayList<>(channelList())}) so that REST-handler threads never touch the live
 * observable collection directly.  Mutations are dispatched to the FX thread via
 * {@link FxThreadHelper#runOnFxThread}.
 */
public class ChannelService
{
    private static final Logger mLog = LoggerFactory.getLogger(ChannelService.class);
    private final PlaylistManager mPlaylistManager;
    private final ChannelProcessingManager mChannelProcessingManager;

    public ChannelService(PlaylistManager playlistManager,
                          ChannelProcessingManager channelProcessingManager)
    {
        mPlaylistManager = playlistManager;
        mChannelProcessingManager = channelProcessingManager;
    }

    // ── Reads ─────────────────────────────────────────────────────────────────

    /** Returns all standard (non-traffic) channels. */
    public List<ChannelDTO> getAllChannels()
    {
        return snapshotChannelDTOs(channel -> true);
    }

    /** Returns only channels that are currently processing. */
    public List<ChannelDTO> getActiveChannels()
    {
        return snapshotChannelDTOs(Channel::isProcessing);
    }

    /** Returns supported type options for channel editor controls. */
    public ChannelTypeOptionsDTO getChannelTypeOptions()
    {
        return new ChannelTypeOptionsDTO(
                DecoderType.PRIMARY_DECODERS.stream().map(Enum::name).toList(),
                DecoderType.AUX_DECODERS.stream().map(Enum::name).toList(),
                EnumSet.allOf(RecorderType.class).stream().map(Enum::name).toList(),
                EnumSet.allOf(EventLogType.class).stream()
                        .filter(type -> type != EventLogType.BINARY_MESSAGE)
                        .map(Enum::name)
                        .toList());
    }

    /** Returns a single channel by its integer channel ID, or empty if not found. */
    public Optional<ChannelDTO> getChannel(int channelId)
    {
        return findChannelDTO(channel -> channel.getChannelID() == channelId);
    }

    /** Returns a single channel by its UUID, or empty if not found. */
    public Optional<ChannelDTO> getChannelByUuid(String uuid)
    {
        if(uuid == null)
        {
            return Optional.empty();
        }

        return findChannelDTO(channel -> uuid.equals(channel.getUuid()));
    }

    /**
     * Returns the current decode-event history retained for an actively processing channel.
     */
    public List<DecodeEventDTO> getDecodeEventHistory(String uuid)
    {
        Channel channel = findByUuid(uuid)
                .orElseThrow(() -> new java.util.NoSuchElementException("Channel not found: " + uuid));
        ProcessingChain processingChain = mChannelProcessingManager.getProcessingChain(channel);

        if(processingChain == null)
        {
            return List.of();
        }

        return processingChain.getDecodeEventHistory().getItems().stream()
                .map(event -> WebDtoMapper.toDecodeEventDTO(channel, event))
                .toList();
    }

    /**
     * Returns the current decoded-message history retained for an actively processing channel.
     */
    public List<MessageHistoryDTO> getMessageHistory(String uuid)
    {
        Channel channel = findByUuid(uuid)
                .orElseThrow(() -> new java.util.NoSuchElementException("Channel not found: " + uuid));
        ProcessingChain processingChain = mChannelProcessingManager.getProcessingChain(channel);

        if(processingChain == null)
        {
            return List.of();
        }

        return processingChain.getMessageHistory().getItems().stream()
                .map(WebDtoMapper::toMessageHistoryDTO)
                .toList();
    }

    // ── Writes ────────────────────────────────────────────────────────────────

    /**
     * Creates a new channel from the given request and adds it to the channel model.
     *
     * @param req channel properties
     * @return DTO of the newly created channel
     */
    public ChannelDTO createChannel(ChannelRequestDTO req)
    {
        String name = req.getName() != null ? req.getName() : "";
        Channel channel = new Channel(name);
        channel.setUuid(UUID.randomUUID().toString());
        applyRequest(channel, req);

        FxThreadHelper.runAndWait(() -> mPlaylistManager.getChannelModel().addChannel(channel));
        return toDTO(channel);
    }

    /**
     * Updates an existing channel identified by UUID.
     *
     * @param uuid UUID of the channel to update
     * @param req  new property values
     * @return updated DTO, or empty if no channel with that UUID exists
     */
    public Optional<ChannelDTO> updateChannel(String uuid, ChannelRequestDTO req)
    {
        Optional<Channel> match = findByUuid(uuid);
        if(match.isEmpty())
        {
            return Optional.empty();
        }
        Channel channel = match.get();
        FxThreadHelper.runAndWait(() -> {
            applyRequest(channel, req);
            // Notify listeners (including PlaylistManager) that the config changed so the playlist is saved.
            mPlaylistManager.getChannelModel().receive(
                    new ChannelEvent(channel, ChannelEvent.Event.NOTIFICATION_CONFIGURATION_CHANGE));
        });
        return Optional.of(toDTO(channel));
    }

    /**
     * Creates a deep copy of an existing channel with a new UUID and a copy-oriented display name.
     */
    public Optional<ChannelDTO> cloneChannel(String uuid)
    {
        Optional<Channel> match = findByUuid(uuid);
        if(match.isEmpty())
        {
            return Optional.empty();
        }

        Channel cloned = match.get().copyOf();
        cloned.setUuid(UUID.randomUUID().toString());
        String originalName = match.get().getName() != null ? match.get().getName().trim() : "Channel";
        cloned.setName(originalName.isEmpty() ? "Channel Copy" : originalName + " Copy");

        FxThreadHelper.runAndWait(() -> mPlaylistManager.getChannelModel().addChannel(cloned));
        return Optional.of(toDTO(cloned));
    }

    /**
     * Deletes the channel identified by UUID, stopping it first if it is processing.
     *
     * @param uuid UUID of the channel to delete
     * @return true if the channel was found and removed, false if not found
     */
    public boolean deleteChannel(String uuid)
    {
        Optional<Channel> match = findByUuid(uuid);
        if(match.isEmpty())
        {
            return false;
        }
        Channel channel = match.get();

        if(channel.isProcessing())
        {
            try
            {
                mChannelProcessingManager.stop(channel);
            }
            catch(ChannelException e)
            {
                mLog.warn("Failed to stop channel '{}' before deletion; channel will not be removed",
                        channel.getName(), e);
                return false;
            }
        }

        FxThreadHelper.runAndWait(() -> mPlaylistManager.getChannelModel().removeChannel(channel));
        return true;
    }

    /**
     * Starts the channel identified by UUID.
     *
     * @param uuid UUID of the channel to start
     * @return updated DTO, or empty if not found
     * @throws ChannelException if the channel cannot be started
     */
    public Optional<ChannelDTO> startChannel(String uuid) throws ChannelException
    {
        Optional<Channel> match = findByUuid(uuid);
        if(match.isEmpty())
        {
            return Optional.empty();
        }
        Channel channel = match.get();
        mChannelProcessingManager.start(channel);
        return Optional.of(toDTO(channel));
    }

    /**
     * Stops the channel identified by UUID.
     *
     * @param uuid UUID of the channel to stop
     * @return updated DTO, or empty if not found
     * @throws ChannelException if the channel cannot be stopped
     */
    public Optional<ChannelDTO> stopChannel(String uuid) throws ChannelException
    {
        Optional<Channel> match = findByUuid(uuid);
        if(match.isEmpty())
        {
            return Optional.empty();
        }
        Channel channel = match.get();
        mChannelProcessingManager.stop(channel);
        return Optional.of(toDTO(channel));
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private Optional<Channel> findByUuid(String uuid)
    {
        if(uuid == null)
        {
            return Optional.empty();
        }

        return findChannel(channel -> uuid.equals(channel.getUuid()));
    }

    private List<ChannelDTO> snapshotChannelDTOs(Predicate<Channel> filter)
    {
        AtomicReference<List<ChannelDTO>> channels = new AtomicReference<>(List.of());
        FxThreadHelper.runAndWait(() -> channels.set(List.copyOf(mPlaylistManager.getChannelModel().getChannels())
                .stream()
                .filter(filter)
                .map(this::toDTO)
                .collect(Collectors.toList())));
        return channels.get();
    }

    private Optional<ChannelDTO> findChannelDTO(Predicate<Channel> filter)
    {
        AtomicReference<Optional<ChannelDTO>> channel = new AtomicReference<>(Optional.empty());
        FxThreadHelper.runAndWait(() -> channel.set(List.copyOf(mPlaylistManager.getChannelModel().getChannels())
                .stream()
                .filter(filter)
                .findFirst()
                .map(this::toDTO)));
        return channel.get();
    }

    private Optional<Channel> findChannel(Predicate<Channel> filter)
    {
        AtomicReference<Optional<Channel>> channel = new AtomicReference<>(Optional.empty());
        FxThreadHelper.runAndWait(() -> channel.set(List.copyOf(mPlaylistManager.getChannelModel().getChannels())
                .stream()
                .filter(filter)
                .findFirst()));
        return channel.get();
    }

    /**
     * Applies mutable properties from the request DTO onto the channel.
     * Must be called on the FX thread when modifying a channel that is already in the model.
     */
    private void applyRequest(Channel channel, ChannelRequestDTO req)
    {
        if(req.getName() != null)
        {
            channel.setName(req.getName());
        }
        if(req.getSystem() != null)
        {
            channel.setSystem(req.getSystem());
        }
        if(req.getSite() != null)
        {
            channel.setSite(req.getSite());
        }
        if(req.getAliasListName() != null)
        {
            channel.setAliasListName(req.getAliasListName());
        }
        if(req.getFrequencyList() != null && !req.getFrequencyList().isEmpty())
        {
            applyFrequencyList(channel, req.getFrequencyList(), req.getPreferredTuner(), req.getPreferredFrequencyHz(),
                    req.getFrequencyRotationDelayMs());
        }
        else if(req.getFrequencyHz() != null)
        {
            if(channel.getSourceConfiguration() instanceof SourceConfigTuner existing)
            {
                existing.setFrequency(req.getFrequencyHz());
                if(req.getPreferredTuner() != null)
                {
                    existing.setPreferredTuner(blankToNull(req.getPreferredTuner()));
                }
            }
            else if(channel.getSourceConfiguration() != null)
            {
                SourceConfigTuner src = new SourceConfigTuner();
                src.setFrequency(req.getFrequencyHz());
                if(req.getPreferredTuner() != null)
                {
                    src.setPreferredTuner(blankToNull(req.getPreferredTuner()));
                }
                channel.setSourceConfiguration(src);
            }
            else
            {
                SourceConfigTuner src = new SourceConfigTuner();
                src.setFrequency(req.getFrequencyHz());
                if(req.getPreferredTuner() != null)
                {
                    src.setPreferredTuner(blankToNull(req.getPreferredTuner()));
                }
                channel.setSourceConfiguration(src);
            }
        }
        else if(req.getPreferredTuner() != null)
        {
            if(channel.getSourceConfiguration() instanceof SourceConfigTuner existing)
            {
                existing.setPreferredTuner(blankToNull(req.getPreferredTuner()));
            }
            else if(channel.getSourceConfiguration() instanceof SourceConfigTunerMultipleFrequency existing)
            {
                existing.setPreferredTuner(blankToNull(req.getPreferredTuner()));
            }
        }
        if(req.getPreferredFrequencyHz() != null && channel.getSourceConfiguration() instanceof SourceConfigTunerMultipleFrequency multi)
        {
            multi.setPreferredFrequency(req.getPreferredFrequencyHz());
        }
        if(req.getFrequencyRotationDelayMs() != null && channel.getSourceConfiguration() instanceof SourceConfigTunerMultipleFrequency multi)
        {
            multi.setFrequencyRotationDelay(req.getFrequencyRotationDelayMs());
        }
        if(req.getAutoStart() != null)
        {
            channel.setAutoStart(req.getAutoStart());
        }
        if(req.getAutoStartOrder() != null)
        {
            channel.setAutoStartOrder(req.getAutoStartOrder() > 0 ? req.getAutoStartOrder() : null);
        }
        if(req.getDecoderType() != null)
        {
            applyDecoderConfig(channel, req);
        }
        if(req.getAuxiliaryDecoders() != null)
        {
            AuxDecodeConfiguration aux = channel.getAuxDecodeConfiguration();
            aux.clearAuxDecoders();
            List<String> badAux = new ArrayList<>();
            for(String name : req.getAuxiliaryDecoders())
            {
                try
                {
                    aux.addAuxDecoder(io.github.dsheirer.module.decode.DecoderType.valueOf(name));
                }
                catch(IllegalArgumentException e) { badAux.add(name); }
            }
            if(!badAux.isEmpty())
            {
                throw new IllegalArgumentException("Unknown auxiliary decoder type(s): " + badAux);
            }
        }
        if(req.getRecordingTypes() != null)
        {
            RecordConfiguration rec = channel.getRecordConfiguration();
            rec.clearRecorders();
            List<String> badRec = new ArrayList<>();
            for(String name : req.getRecordingTypes())
            {
                try
                {
                    rec.addRecorder(RecorderType.valueOf(name));
                }
                catch(IllegalArgumentException e) { badRec.add(name); }
            }
            if(!badRec.isEmpty())
            {
                throw new IllegalArgumentException("Unknown recording type(s): " + badRec);
            }
        }
        if(req.getEventLogTypes() != null)
        {
            EventLogConfiguration evl = channel.getEventLogConfiguration();
            evl.clear();
            List<String> badEvl = new ArrayList<>();
            for(String name : req.getEventLogTypes())
            {
                try
                {
                    evl.addLogger(EventLogType.valueOf(name));
                }
                catch(IllegalArgumentException e) { badEvl.add(name); }
            }
            if(!badEvl.isEmpty())
            {
                throw new IllegalArgumentException("Unknown event log type(s): " + badEvl);
            }
        }
    }

    private void applyFrequencyList(Channel channel, List<Long> requestedFrequencies, String preferredTuner,
                                    Long preferredFrequencyHz, Integer frequencyRotationDelayMs)
    {
        List<Long> frequencies = requestedFrequencies.stream()
                .filter(java.util.Objects::nonNull)
                .map(Long::longValue)
                .toList();

        if(frequencies.isEmpty())
        {
            throw new IllegalArgumentException("frequencyList must contain at least one frequency");
        }

        if(frequencies.stream().anyMatch(frequency -> frequency <= 0L))
        {
            throw new IllegalArgumentException("frequencyList must contain only positive frequencies");
        }

        if(frequencies.size() == 1)
        {
            SourceConfigTuner sourceConfig = new SourceConfigTuner();
            sourceConfig.setFrequency(frequencies.get(0));
            sourceConfig.setPreferredTuner(blankToNull(preferredTuner));
            channel.setSourceConfiguration(sourceConfig);
            return;
        }

        SourceConfigTunerMultipleFrequency sourceConfig = new SourceConfigTunerMultipleFrequency();
        sourceConfig.setFrequencies(new ArrayList<>(frequencies));
        sourceConfig.setPreferredTuner(blankToNull(preferredTuner));
        if(preferredFrequencyHz != null)
        {
            sourceConfig.setPreferredFrequency(preferredFrequencyHz);
        }
        if(frequencyRotationDelayMs != null)
        {
            sourceConfig.setFrequencyRotationDelay(frequencyRotationDelayMs);
        }
        channel.setSourceConfiguration(sourceConfig);
    }

    private static String blankToNull(String value)
    {
        if(value == null)
        {
            return null;
        }

        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private void applyDecoderConfig(Channel channel, ChannelRequestDTO req)
    {
        Map<String, Object> cfg = req.getDecoderConfig() != null ? req.getDecoderConfig() : Collections.emptyMap();
        List<String> invalidEnumValues = new ArrayList<>();

        DecodeConfiguration decode = switch(req.getDecoderType())
        {
            case "P25_PHASE1" -> {
                DecodeConfigP25Phase1 c = new DecodeConfigP25Phase1();
                c.setTrafficChannelPoolSize(getInt(cfg, "trafficChannelPoolSize", c.getTrafficChannelPoolSize(), invalidEnumValues));
                c.setIgnoreDataCalls(getBool(cfg, "ignoreDataCalls", c.getIgnoreDataCalls(), invalidEnumValues));
                String mod = getStr(cfg, "modulation", null);
                if(mod != null)
                {
                    Modulation parsed = parseEnumValue(Modulation.class, mod, "modulation", invalidEnumValues);
                    if(parsed != null)
                    {
                        c.setModulation(parsed);
                    }
                }
                yield c;
            }
            case "P25_PHASE2" -> {
                DecodeConfigP25Phase2 c = new DecodeConfigP25Phase2();
                c.setTrafficChannelPoolSize(getInt(cfg, "trafficChannelPoolSize", c.getTrafficChannelPoolSize(), invalidEnumValues));
                c.setIgnoreDataCalls(getBool(cfg, "ignoreDataCalls", c.getIgnoreDataCalls(), invalidEnumValues));
                c.setAutoDetectScrambleParameters(getBool(cfg, "autoDetectScrambleParameters",
                        c.isAutoDetectScrambleParameters(), invalidEnumValues));
                yield c;
            }
            case "DMR" -> {
                DecodeConfigDMR c = new DecodeConfigDMR();
                c.setTrafficChannelPoolSize(getInt(cfg, "trafficChannelPoolSize", c.getTrafficChannelPoolSize(), invalidEnumValues));
                c.setIgnoreDataCalls(getBool(cfg, "ignoreDataCalls", c.getIgnoreDataCalls(), invalidEnumValues));
                c.setIgnoreCRCChecksums(getBool(cfg, "ignoreCRCChecksums", c.getIgnoreCRCChecksums(), invalidEnumValues));
                c.setUseCompressedTalkgroups(getBool(cfg, "useCompressedTalkgroups",
                        c.isUseCompressedTalkgroups(), invalidEnumValues));
                yield c;
            }
            case "MPT1327" -> {
                DecodeConfigMPT1327 c = new DecodeConfigMPT1327();
                c.setChannelMapName(getStr(cfg, "channelMapName", c.getChannelMapName()));
                c.setCallTimeoutSeconds(getInt(cfg, "callTimeoutSeconds", c.getCallTimeoutSeconds(), invalidEnumValues));
                c.setTrafficChannelPoolSize(getInt(cfg, "trafficChannelPoolSize", c.getTrafficChannelPoolSize(), invalidEnumValues));
                String sync = getStr(cfg, "sync", null);
                if(sync != null)
                {
                    Sync parsed = parseEnumValue(Sync.class, sync, "sync", invalidEnumValues);
                    if(parsed != null)
                    {
                        c.setSync(parsed);
                    }
                }
                yield c;
            }
            case "LTR" -> {
                DecodeConfigLTRStandard c = new DecodeConfigLTRStandard();
                String dir = getStr(cfg, "messageDirection", null);
                if(dir != null)
                {
                    MessageDirection parsed = parseEnumValue(MessageDirection.class, dir, "messageDirection", invalidEnumValues);
                    if(parsed != null)
                    {
                        c.setMessageDirection(parsed);
                    }
                }
                yield c;
            }
            case "LTR_NET" -> {
                DecodeConfigLTRNet c = new DecodeConfigLTRNet();
                String dir = getStr(cfg, "messageDirection", null);
                if(dir != null)
                {
                    MessageDirection parsed = parseEnumValue(MessageDirection.class, dir, "messageDirection", invalidEnumValues);
                    if(parsed != null)
                    {
                        c.setMessageDirection(parsed);
                    }
                }
                yield c;
            }
            case "NBFM" -> {
                DecodeConfigNBFM c = new DecodeConfigNBFM();
                String bw = getStr(cfg, "bandwidth", null);
                if(bw != null)
                {
                    DecodeConfigAnalog.Bandwidth parsed = parseEnumValue(DecodeConfigAnalog.Bandwidth.class,
                            bw, "bandwidth", invalidEnumValues);
                    if(parsed != null)
                    {
                        c.setBandwidth(parsed);
                    }
                }
                c.setTalkgroup(getInt(cfg, "talkgroup", c.getTalkgroup(), invalidEnumValues));
                c.setAudioFilter(getBool(cfg, "audioFilter", c.isAudioFilter(), invalidEnumValues));
                yield c;
            }
            case "AM" -> {
                DecodeConfigAM c = new DecodeConfigAM();
                String bw = getStr(cfg, "bandwidth", null);
                if(bw != null)
                {
                    DecodeConfigAnalog.Bandwidth parsed = parseEnumValue(DecodeConfigAnalog.Bandwidth.class,
                            bw, "bandwidth", invalidEnumValues);
                    if(parsed != null)
                    {
                        c.setBandwidth(parsed);
                    }
                }
                c.setTalkgroup(getInt(cfg, "talkgroup", c.getTalkgroup(), invalidEnumValues));
                c.setSquelchThreshold(getInt(cfg, "squelchThreshold", c.getSquelchThreshold(), invalidEnumValues));
                c.setSquelchAutoTrack(getBool(cfg, "squelchAutoTrack", c.isSquelchAutoTrack(), invalidEnumValues));
                yield c;
            }
            case "PASSPORT" -> new DecodeConfigPassport();
            default -> throw new IllegalArgumentException("Unknown decoder type: " + req.getDecoderType());
        };

        if(!invalidEnumValues.isEmpty())
        {
            throw new IllegalArgumentException("Invalid enum value(s): " + invalidEnumValues);
        }

        channel.setDecodeConfiguration(decode);
    }

    private static <E extends Enum<E>> E parseEnumValue(Class<E> type, String value, String fieldName,
                                                        List<String> invalidValues)
    {
        try
        {
            return Enum.valueOf(type, value);
        }
        catch(IllegalArgumentException e)
        {
            invalidValues.add(fieldName + "=" + value);
            return null;
        }
    }

    private static int getInt(Map<String, Object> m, String key, int def, List<String> invalidKeys)
    {
        Object v = m.get(key);

        if(v instanceof Number n)
        {
            if((n instanceof Double || n instanceof Float) && (!Double.isFinite(n.doubleValue())
                    || n.doubleValue() != Math.rint(n.doubleValue())))
            {
                if(invalidKeys != null)
                {
                    invalidKeys.add(key + "=" + n);
                }
                else
                {
                    mLog.warn("ChannelService: non-integral decoder config key={} value={}", key, n);
                }
                return def;
            }

            long longVal = n.longValue();
            if(longVal < Integer.MIN_VALUE || longVal > Integer.MAX_VALUE)
            {
                if(invalidKeys != null)
                {
                    invalidKeys.add(key + "=" + longVal);
                }
                else
                {
                    mLog.warn("ChannelService: integer overflow for decoder config key={} value={}", key, longVal);
                }
                return def;
            }
            return n.intValue();
        }

        if(v instanceof String s)
        {
            String trimmed = s.trim();

            if(trimmed.isEmpty())
            {
                return def;
            }

            try
            {
                return Integer.parseInt(trimmed);
            }
            catch(NumberFormatException e)
            {
                if(invalidKeys != null)
                {
                    invalidKeys.add(key + "=" + trimmed);
                }
                else
                {
                    mLog.warn("ChannelService: ignoring non-integer decoder config value key={} value={}", key, trimmed);
                }
                return def;
            }
        }

        return def;
    }

    private static boolean getBool(Map<String, Object> m, String key, boolean def, List<String> invalidKeys)
    {
        Object v = m.get(key);
        if(v instanceof Boolean b)
        {
            return b;
        }
        if(v instanceof String s)
        {
            String trimmed = s.trim();
            if(trimmed.equalsIgnoreCase("true") || trimmed.equals("1"))
            {
                return true;
            }
            if(trimmed.equalsIgnoreCase("false") || trimmed.equals("0"))
            {
                return false;
            }

            if(invalidKeys != null)
            {
                invalidKeys.add(key + "=" + trimmed);
            }
        }
        return def;
    }

    private static String getStr(Map<String, Object> m, String key, String def)
    {
        Object v = m.get(key);
        return v instanceof String s ? s : def;
    }

    // ── Mapping ───────────────────────────────────────────────────────────────

    private ChannelDTO toDTO(Channel channel)
    {
        String decoderType = channel.getDecodeConfiguration() != null
                ? channel.getDecodeConfiguration().getDecoderType().name()
                : null;

        Map<String, Object> decoderConfig = toDecoderConfigMap(channel.getDecodeConfiguration());

        List<String> auxDecoders = channel.getAuxDecodeConfiguration().getAuxDecoders()
                .stream().map(Enum::name).collect(Collectors.toList());

        List<String> recordingTypes = channel.getRecordConfiguration().getRecorders()
                .stream().map(Enum::name).collect(Collectors.toList());

        List<String> eventLogTypes = channel.getEventLogConfiguration().getLoggers()
                .stream().map(Enum::name).collect(Collectors.toList());

        Integer autoStartOrder = channel.hasAutoStartOrder() ? channel.getAutoStartOrder() : null;
        String preferredTuner = null;
        Long preferredFrequencyHz = null;
        Integer frequencyRotationDelayMs = null;

        if(channel.getSourceConfiguration() instanceof SourceConfigTuner sourceConfig)
        {
            preferredTuner = sourceConfig.getPreferredTuner();
        }
        else if(channel.getSourceConfiguration() instanceof SourceConfigTunerMultipleFrequency sourceConfig)
        {
            preferredTuner = sourceConfig.getPreferredTuner();
            preferredFrequencyHz = sourceConfig.getPreferredFrequency();
            frequencyRotationDelayMs = sourceConfig.getFrequencyRotationDelay();
        }

        return new ChannelDTO(
                channel.getChannelID(),
                channel.getUuid(),
                channel.getName(),
                channel.getSystem(),
                channel.getSite(),
                channel.getAliasListName(),
                decoderType,
                List.copyOf(channel.getFrequencyList()),
                // enabled = true means this is a user-managed channel (not an auto-created traffic channel)
                !channel.isTrafficChannel(),
                channel.isProcessing(),
                channel.isAutoStart(),
                decoderConfig,
                auxDecoders,
                recordingTypes,
                eventLogTypes,
                autoStartOrder,
                preferredTuner,
                preferredFrequencyHz,
                frequencyRotationDelayMs
        );
    }

    private Map<String, Object> toDecoderConfigMap(DecodeConfiguration config)
    {
        if(config == null)
        {
            return Collections.emptyMap();
        }
        Map<String, Object> map = new LinkedHashMap<>();
        if(config instanceof DecodeConfigP25Phase1 c)
        {
            map.put("trafficChannelPoolSize", c.getTrafficChannelPoolSize());
            map.put("ignoreDataCalls", c.getIgnoreDataCalls());
            if(c.getModulation() != null)
            {
                map.put("modulation", c.getModulation().name());
            }
        }
        else if(config instanceof DecodeConfigP25Phase2 c)
        {
            map.put("trafficChannelPoolSize", c.getTrafficChannelPoolSize());
            map.put("ignoreDataCalls", c.getIgnoreDataCalls());
            map.put("autoDetectScrambleParameters", c.isAutoDetectScrambleParameters());
        }
        else if(config instanceof DecodeConfigDMR c)
        {
            map.put("trafficChannelPoolSize", c.getTrafficChannelPoolSize());
            map.put("ignoreDataCalls", c.getIgnoreDataCalls());
            map.put("ignoreCRCChecksums", c.getIgnoreCRCChecksums());
            map.put("useCompressedTalkgroups", c.isUseCompressedTalkgroups());
        }
        else if(config instanceof DecodeConfigMPT1327 c)
        {
            map.put("channelMapName", c.getChannelMapName());
            map.put("callTimeoutSeconds", c.getCallTimeoutSeconds());
            map.put("trafficChannelPoolSize", c.getTrafficChannelPoolSize());
            if(c.getSync() != null)
            {
                map.put("sync", c.getSync().name());
            }
        }
        else if(config instanceof DecodeConfigLTRStandard c)
        {
            if(c.getMessageDirection() != null)
            {
                map.put("messageDirection", c.getMessageDirection().name());
            }
        }
        else if(config instanceof DecodeConfigLTRNet c)
        {
            if(c.getMessageDirection() != null)
            {
                map.put("messageDirection", c.getMessageDirection().name());
            }
        }
        else if(config instanceof DecodeConfigNBFM c)
        {
            map.put("bandwidth", c.getBandwidth() != null ? c.getBandwidth().name() : null);
            map.put("talkgroup", c.getTalkgroup());
            map.put("audioFilter", c.isAudioFilter());
        }
        else if(config instanceof DecodeConfigAM c)
        {
            map.put("bandwidth", c.getBandwidth() != null ? c.getBandwidth().name() : null);
            map.put("talkgroup", c.getTalkgroup());
            map.put("squelchThreshold", c.getSquelchThreshold());
            map.put("squelchAutoTrack", c.isSquelchAutoTrack());
        }
        return map;
    }

    public Map<String, Object> getDecoderConfigDefaults(String decoderType)
    {
        if(decoderType == null || decoderType.isBlank())
        {
            return Collections.emptyMap();
        }

        DecodeConfiguration config = switch(decoderType)
        {
            case "P25_PHASE1" -> new DecodeConfigP25Phase1();
            case "P25_PHASE2" -> new DecodeConfigP25Phase2();
            case "DMR" -> new DecodeConfigDMR();
            case "MPT1327" -> new DecodeConfigMPT1327();
            case "LTR" -> new DecodeConfigLTRStandard();
            case "LTR_NET" -> new DecodeConfigLTRNet();
            case "NBFM" -> new DecodeConfigNBFM();
            case "AM" -> new DecodeConfigAM();
            case "PASSPORT" -> new DecodeConfigPassport();
            default -> null;
        };

        return config == null ? Collections.emptyMap() : toDecoderConfigMap(config);
    }
}
