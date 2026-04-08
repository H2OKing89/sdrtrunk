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

import io.github.dsheirer.alias.Alias;
import io.github.dsheirer.alias.id.AliasID;
import io.github.dsheirer.controller.channel.Channel;
import io.github.dsheirer.gui.playlist.radioreference.EnrichedSite;
import io.github.dsheirer.gui.playlist.radioreference.Level;
import io.github.dsheirer.gui.playlist.radioreference.RadioReferenceDecoder;
import io.github.dsheirer.gui.playlist.radioreference.TalkgroupEncryption;
import io.github.dsheirer.module.decode.DecoderFactory;
import io.github.dsheirer.module.decode.DecoderType;
import io.github.dsheirer.module.decode.config.DecodeConfiguration;
import io.github.dsheirer.module.decode.dmr.DecodeConfigDMR;
import io.github.dsheirer.module.decode.dmr.channel.TimeslotFrequency;
import io.github.dsheirer.module.decode.p25.phase1.DecodeConfigP25Phase1;
import io.github.dsheirer.module.decode.p25.phase1.Modulation;
import io.github.dsheirer.module.decode.p25.phase2.DecodeConfigP25Phase2;
import io.github.dsheirer.module.decode.p25.phase2.enumeration.ScrambleParameters;
import io.github.dsheirer.playlist.PlaylistManager;
import io.github.dsheirer.preference.UserPreferences;
import io.github.dsheirer.preference.radioreference.RadioReferencePreference;
import io.github.dsheirer.protocol.Protocol;
import io.github.dsheirer.rrapi.RadioReferenceException;
import io.github.dsheirer.rrapi.RadioReferenceService;
import io.github.dsheirer.rrapi.response.Fault;
import io.github.dsheirer.rrapi.type.AuthorizationInformation;
import io.github.dsheirer.rrapi.type.Country;
import io.github.dsheirer.rrapi.type.CountryInfo;
import io.github.dsheirer.rrapi.type.County;
import io.github.dsheirer.rrapi.type.CountyInfo;
import io.github.dsheirer.rrapi.type.Flavor;
import io.github.dsheirer.rrapi.type.RadioNetwork;
import io.github.dsheirer.rrapi.type.Site;
import io.github.dsheirer.rrapi.type.SiteFrequency;
import io.github.dsheirer.rrapi.type.State;
import io.github.dsheirer.rrapi.type.StateInfo;
import io.github.dsheirer.rrapi.type.System;
import io.github.dsheirer.rrapi.type.SystemInformation;
import io.github.dsheirer.rrapi.type.Tag;
import io.github.dsheirer.rrapi.type.Talkgroup;
import io.github.dsheirer.rrapi.type.TalkgroupCategory;
import io.github.dsheirer.rrapi.type.Type;
import io.github.dsheirer.rrapi.type.Voice;
import io.github.dsheirer.service.radioreference.RadioReference;
import io.github.dsheirer.source.config.SourceConfigTuner;
import io.github.dsheirer.source.config.SourceConfigTunerMultipleFrequency;
import io.github.dsheirer.web.FxThreadHelper;
import io.github.dsheirer.web.dto.RadioReferenceBrowserDTO;
import io.github.dsheirer.web.dto.RadioReferenceImportRequestDTO;
import io.github.dsheirer.web.dto.RadioReferenceImportResultDTO;
import io.github.dsheirer.web.dto.RadioReferenceLocationDTO;
import io.github.dsheirer.web.dto.RadioReferenceLoginRequestDTO;
import io.github.dsheirer.web.dto.RadioReferenceLoginStatusDTO;
import io.github.dsheirer.web.dto.RadioReferenceSiteDTO;
import io.github.dsheirer.web.dto.RadioReferenceSiteFrequencyDTO;
import io.github.dsheirer.web.dto.RadioReferenceSystemDetailsDTO;
import io.github.dsheirer.web.dto.RadioReferenceSystemSummaryDTO;
import io.github.dsheirer.web.dto.RadioReferenceTalkgroupCategoryDTO;
import io.github.dsheirer.web.dto.RadioReferenceTalkgroupDTO;
import io.github.dsheirer.web.exception.BadRequestException;
import io.github.dsheirer.web.exception.InternalServerException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;

/**
 * Service facade for RadioReference login, browsing, and import workflows.
 */
public class IntegrationService
{
    private final PlaylistManager mPlaylistManager;
    private final UserPreferences mUserPreferences;
    private final Object mImportPreferenceLock = new Object();

    private enum ChannelMode
    {
        CONTROL,
        CONTROL_AND_ALTERNATES,
        ALL
    }

    private enum ChannelGrouping
    {
        SINGLE,
        FOR_EACH
    }

    public IntegrationService(PlaylistManager playlistManager, UserPreferences userPreferences)
    {
        mPlaylistManager = playlistManager;
        mUserPreferences = userPreferences;
    }

    public RadioReferenceLoginStatusDTO login(RadioReferenceLoginRequestDTO request)
    {
        String username = trimToNull(request.getUsername());
        String password = trimToNull(request.getPassword());

        if(username == null)
        {
            throw new BadRequestException("username must not be blank");
        }

        if(password == null)
        {
            throw new BadRequestException("password must not be blank");
        }

        RadioReference.LoginStatus loginStatus;

        try
        {
            loginStatus = RadioReference.testConnectionWithExp(username, password);
        }
        catch(RadioReferenceException e)
        {
            throw translateRadioReferenceException("authenticate with RadioReference", e);
        }

        if(loginStatus == RadioReference.LoginStatus.INVALID_LOGIN)
        {
            throw new BadRequestException("Invalid RadioReference username or password");
        }

        RadioReferencePreference preference = mUserPreferences.getRadioReferencePreference();
        boolean storeCredentials = Boolean.TRUE.equals(request.getStoreCredentials());

        if(storeCredentials)
        {
            preference.setStoreCredentials(true);
            preference.setUserName(username);
            preference.setPassword(password);
        }
        else
        {
            preference.removeStoredCredentials();
        }

        AuthorizationInformation authorizationInformation = RadioReference.getAuthorizatonInformation(username, password);
        getRadioReference().setAuthorizationInformation(authorizationInformation);
        return toLoginStatusDTO(getRadioReference());
    }

    public RadioReferenceBrowserDTO getSystems(Integer countryId, Integer stateId, Integer countyId, Integer systemId)
    {
        RadioReference radioReference = ensureRadioReferenceReady();
        RadioReferenceLoginStatusDTO status = toLoginStatusDTO(radioReference);

        if(!status.available() || !status.premiumAccount())
        {
            return emptyBrowser(status);
        }

        try
        {
            RadioReferenceService service = radioReference.getService();
            RadioReferenceDecoder decoder = createDecoder(service);
            RadioReferencePreference preference = mUserPreferences.getRadioReferencePreference();

            List<Country> countries = safeList(service.getCountries());
            Integer selectedCountryId = resolveSelectionId(countryId, preference.getPreferredCountryId(), countries,
                    Country::getCountryId, true, "countryId");
            List<RadioReferenceLocationDTO> countryOptions = countries.stream()
                    .map(country -> new RadioReferenceLocationDTO(country.getCountryId(), normalizeReferenceName(country.getName())))
                    .toList();

            CountryInfo countryInfo = selectedCountryId != null ? service.getCountryInfo(selectedCountryId) : null;
            List<State> states = countryInfo != null ? safeList(countryInfo.getStates()) : List.of();
            Integer selectedStateId = resolveSelectionId(stateId, preference.getPreferredStateId(), states,
                    State::getStateId, false, "stateId");
            List<RadioReferenceLocationDTO> stateOptions = states.stream()
                    .map(state -> new RadioReferenceLocationDTO(state.getStateId(), normalizeReferenceName(state.getName())))
                    .toList();

            StateInfo stateInfo = selectedStateId != null ? service.getStateInfo(selectedStateId) : null;
            List<County> counties = stateInfo != null ? safeList(stateInfo.getCounties()) : List.of();
            Integer selectedCountyId = resolveSelectionId(countyId, preference.getPreferredCountyId(), counties,
                    County::getCountyId, false, "countyId");
            List<RadioReferenceLocationDTO> countyOptions = counties.stream()
                    .map(county -> new RadioReferenceLocationDTO(county.getCountyId(), normalizeReferenceName(county.getName())))
                    .toList();

            CountyInfo countyInfo = selectedCountyId != null ? service.getCountyInfo(selectedCountyId) : null;
            List<System> systems = countyInfo != null ? safeList(countyInfo.getSystems())
                    : stateInfo != null ? safeList(stateInfo.getSystems()) : List.of();
            Level systemLevel = countyInfo != null ? Level.COUNTY : Level.STATE;
            Integer selectedSystemId = resolveSelectionId(systemId, preference.getPreferredSystemId(systemLevel), systems,
                    System::getSystemId, false, "systemId");
            List<RadioReferenceSystemSummaryDTO> systemOptions = systems.stream()
                    .map(system -> toSystemSummaryDTO(system, decoder))
                    .sorted(Comparator.comparing(RadioReferenceSystemSummaryDTO::name,
                            Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                    .toList();

            if(selectedCountryId != null)
            {
                preference.setPreferredCountryId(selectedCountryId);
            }

            if(selectedStateId != null)
            {
                preference.setPreferredStateId(selectedStateId);
            }

            if(selectedCountyId != null)
            {
                preference.setPreferredCountyId(selectedCountyId);
            }

            if(selectedSystemId != null)
            {
                preference.setPreferredSystemId(selectedSystemId, systemLevel);
            }

            RadioReferenceSystemDetailsDTO selectedSystem = null;

            if(selectedSystemId != null)
            {
                System system = findRequiredById(systems, selectedSystemId, System::getSystemId, "systemId");
                selectedSystem = loadSystemDetails(service, decoder, system);
            }

            return new RadioReferenceBrowserDTO(
                    status,
                    systemLevel.name(),
                    selectedCountryId,
                    selectedStateId,
                    selectedCountyId,
                    selectedSystemId,
                    List.copyOf(countryOptions),
                    List.copyOf(stateOptions),
                    List.copyOf(countyOptions),
                    List.copyOf(systemOptions),
                    selectedSystem
            );
        }
        catch(RadioReferenceException e)
        {
            throw translateRadioReferenceException("load RadioReference systems", e);
        }
    }

    public RadioReferenceImportResultDTO importSystem(RadioReferenceImportRequestDTO request)
    {
        RadioReference radioReference = ensureRadioReferenceReady();
        RadioReferenceLoginStatusDTO status = toLoginStatusDTO(radioReference);

        if(!status.available() || !status.premiumAccount())
        {
            throw new BadRequestException("RadioReference premium login is required before importing");
        }

        boolean importChannels = request.getImportChannels() == null || request.getImportChannels();
        boolean importTalkgroups = request.getImportTalkgroups() == null || request.getImportTalkgroups();

        if(!importChannels && !importTalkgroups)
        {
            throw new BadRequestException("Select channels, talkgroups, or both for import");
        }

        String aliasListName = trimToNull(request.getAliasListName());

        if(aliasListName == null)
        {
            throw new BadRequestException("aliasListName must not be blank");
        }

        Set<Integer> requestedSiteIds = toIdSet(request.getSiteIds());
        Set<Integer> requestedTalkgroupIds = toIdSet(request.getTalkgroupIds());

        if(importChannels && requestedSiteIds.isEmpty())
        {
            throw new BadRequestException("Select at least one site to import");
        }

        if(importTalkgroups && requestedTalkgroupIds.isEmpty())
        {
            throw new BadRequestException("Select at least one talkgroup to import");
        }

        try
        {
            RadioReferenceService service = radioReference.getService();
            RadioReferenceDecoder decoder = createDecoder(service);

            System system = loadRequestedSystem(service, request.getStateId(), request.getCountyId(), request.getSystemId());

            if(!decoder.hasSupportedProtocol(system))
            {
                throw new BadRequestException("Selected RadioReference system is not supported by sdrtrunk");
            }

            SystemInformation systemInformation = service.getSystemInformation(system.getSystemId());
            List<Site> availableSites = safeList(service.getSites(system.getSystemId()));
            List<Talkgroup> availableTalkgroups = safeList(service.getTalkgroups(system.getSystemId()));
            List<TalkgroupCategory> categories = safeList(service.getTalkgroupCategories(system.getSystemId()));
            Map<Integer, String> categoryNames = categories.stream()
                    .collect(Collectors.toMap(TalkgroupCategory::getTalkgroupCategoryId, TalkgroupCategory::getName,
                            (left, right) -> left, HashMap::new));

            if(importChannels)
            {
                validateRequestedIds(requestedSiteIds, availableSites, Site::getSiteId, "site");
            }

            if(importTalkgroups)
            {
                validateRequestedIds(requestedTalkgroupIds, availableTalkgroups, Talkgroup::getTalkgroupId,
                        "talkgroup");
            }

            Map<Integer, CountyInfo> countyInfoCache = new HashMap<>();
            Set<String> existingAliasKeys = snapshotExistingTalkgroupAliasKeys(aliasListName);
            Set<String> existingChannelFingerprints = snapshotExistingChannelFingerprints();
            List<Alias> aliasesToCreate = new ArrayList<>();
            List<Channel> channelsToCreate = new ArrayList<>();
            List<String> warnings = new ArrayList<>();
            int aliasesSkipped = 0;
            int channelsSkipped = 0;
            Boolean requestedMarkEncrypted = request.getMarkEncryptedTalkgroupsDoNotMonitor();
            boolean markEncryptedDoNotMonitor;

            synchronized(mImportPreferenceLock)
            {
                markEncryptedDoNotMonitor = requestedMarkEncrypted == null
                        ? status.encryptedTalkgroupsDoNotMonitor()
                        : requestedMarkEncrypted;

                if(requestedMarkEncrypted != null)
                {
                    mUserPreferences.getRadioReferencePreference()
                            .setEncryptedTalkgroupDoNotMonitor(markEncryptedDoNotMonitor);
                }
            }

            if(importTalkgroups)
            {
                for(Talkgroup talkgroup : availableTalkgroups)
                {
                    if(!requestedTalkgroupIds.contains(talkgroup.getTalkgroupId()))
                    {
                        continue;
                    }

                    io.github.dsheirer.alias.id.talkgroup.Talkgroup talkgroupAliasId =
                            decoder.getTalkgroupAliasId(talkgroup, system);
                    String aliasKey = aliasKey(talkgroupAliasId.getProtocol(), talkgroupAliasId.getValue());

                    if(existingAliasKeys.contains(aliasKey))
                    {
                        aliasesSkipped++;
                        continue;
                    }

                    Alias alias = decoder.createAlias(talkgroup, system, aliasListName,
                            categoryNames.get(talkgroup.getTalkgroupCategoryId()));
                    alias.setUuid(UUID.randomUUID().toString());

                    if(markEncryptedDoNotMonitor
                            && TalkgroupEncryption.lookup(talkgroup.getEncryptionState()) == TalkgroupEncryption.FULL)
                    {
                        alias.addAliasID(new io.github.dsheirer.alias.id.priority.Priority(
                                io.github.dsheirer.alias.id.priority.Priority.DO_NOT_MONITOR));
                    }

                    existingAliasKeys.add(aliasKey);
                    aliasesToCreate.add(alias);
                }
            }

            if(importChannels)
            {
                ChannelMode channelMode = parseChannelMode(request.getChannelMode());
                ChannelGrouping channelGrouping = parseChannelGrouping(request.getChannelGrouping());

                if(decoder.isLTR(system))
                {
                    if(channelMode != ChannelMode.ALL)
                    {
                        warnings.add("LTR systems import all frequencies for each selected site");
                    }

                    if(channelGrouping != ChannelGrouping.FOR_EACH)
                    {
                        warnings.add("LTR systems create one channel per frequency");
                    }

                    channelMode = ChannelMode.ALL;
                    channelGrouping = ChannelGrouping.FOR_EACH;
                }

                for(Site site : availableSites)
                {
                    if(!requestedSiteIds.contains(site.getSiteId()))
                    {
                        continue;
                    }

                    CountyInfo countyInfo = loadCountyInfo(service, site.getCountyId(), countyInfoCache);
                    EnrichedSite enrichedSite = new EnrichedSite(site, countyInfo);
                    List<SiteFrequency> importFrequencies = selectImportFrequencies(system, site, decoder, channelMode);

                    if(importFrequencies.isEmpty())
                    {
                        channelsSkipped++;
                        warnings.add("No usable frequencies found for site '" + describeSite(enrichedSite) + "'");
                        continue;
                    }

                    List<Channel> siteChannels = buildChannelsForSite(system, systemInformation, site, enrichedSite,
                            decoder, aliasListName, channelMode, channelGrouping, importFrequencies);

                    if(siteChannels.isEmpty())
                    {
                        channelsSkipped++;
                        warnings.add("No channels were created for site '" + describeSite(enrichedSite) + "'");
                        continue;
                    }

                    for(Channel channel : siteChannels)
                    {
                        String fingerprint = buildChannelFingerprint(channel);

                        if(existingChannelFingerprints.contains(fingerprint))
                        {
                            channelsSkipped++;
                            warnings.add("Skipped duplicate channel for site '" + describeSite(enrichedSite) + "'");
                            continue;
                        }

                        existingChannelFingerprints.add(fingerprint);
                        channelsToCreate.add(channel);
                    }
                }
            }

            FxThreadHelper.runAndWait(() -> {
                mPlaylistManager.getAliasModel().addAliasList(aliasListName);

                if(!aliasesToCreate.isEmpty())
                {
                    mPlaylistManager.getAliasModel().addAliases(aliasesToCreate);
                }

                for(Channel channel : channelsToCreate)
                {
                    mPlaylistManager.getChannelModel().addChannel(channel);
                }

                mPlaylistManager.schedulePlaylistSave();
            });

            return new RadioReferenceImportResultDTO(
                    channelsToCreate.size(),
                    channelsSkipped,
                    aliasesToCreate.size(),
                    aliasesSkipped,
                    List.copyOf(warnings)
            );
        }
        catch(RadioReferenceException e)
        {
            throw translateRadioReferenceException("import RadioReference system", e);
        }
    }

    private RadioReference getRadioReference()
    {
        return mPlaylistManager.getRadioReference();
    }

    private RadioReference ensureRadioReferenceReady()
    {
        RadioReference radioReference = getRadioReference();
        RadioReferencePreference preference = mUserPreferences.getRadioReferencePreference();

        if(trimToNull(radioReference.userNameProperty().get()) == null && preference.hasStoredCredentials())
        {
            AuthorizationInformation authorizationInformation = preference.getAuthorizationInformation();

            if(authorizationInformation != null)
            {
                radioReference.setAuthorizationInformation(authorizationInformation);
            }
        }

        return radioReference;
    }

    private RadioReferenceLoginStatusDTO toLoginStatusDTO(RadioReference radioReference)
    {
        RadioReferencePreference preference = mUserPreferences.getRadioReferencePreference();

        return new RadioReferenceLoginStatusDTO(
                trimToNull(radioReference.userNameProperty().get()),
                trimToNull(radioReference.accountExpiresProperty().get()),
                radioReference.getLoginStatus().name(),
                radioReference.availableProperty().get(),
                radioReference.premiumAccountProperty().get(),
                preference.hasStoredCredentials(),
                preference.isStoreCredentials(),
                preference.isEncryptedTalkgroupDoNotMonitor()
        );
    }

    private RadioReferenceBrowserDTO emptyBrowser(RadioReferenceLoginStatusDTO status)
    {
        return new RadioReferenceBrowserDTO(
                status,
                Level.STATE.name(),
                null,
                null,
                null,
                null,
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                null
        );
    }

    private RadioReferenceDecoder createDecoder(RadioReferenceService service) throws RadioReferenceException
    {
        Map<Integer, Type> typeMap = service.getTypesMap();
        Map<Integer, Flavor> flavorMap = service.getFlavorsMap();
        Map<Integer, Voice> voiceMap = service.getVoicesMap();
        Map<Integer, Tag> tagMap = service.getTagsMap();
        return new RadioReferenceDecoder(mUserPreferences, typeMap, flavorMap, voiceMap, tagMap);
    }

    private RadioReferenceSystemSummaryDTO toSystemSummaryDTO(System system, RadioReferenceDecoder decoder)
    {
        Type type = decoder.getType(system);
        Flavor flavor = decoder.getFlavor(system);
        Voice voice = decoder.getVoice(system);

        return new RadioReferenceSystemSummaryDTO(
                system.getSystemId(),
                system.getName(),
                type != null ? type.getName() : null,
                flavor != null ? flavor.getName() : null,
                voice != null ? voice.getName() : null,
                decoder.hasSupportedProtocol(system)
        );
    }

    private RadioReferenceSystemDetailsDTO loadSystemDetails(RadioReferenceService service, RadioReferenceDecoder decoder,
                                                             System system) throws RadioReferenceException
    {
        int systemId = system.getSystemId();

        // Fetch categories, talkgroups, and sites in parallel — these are independent SOAP calls
        // and CachingRadioReferenceService / HttpClient are both thread-safe for concurrent reads.
        try(var executor = Executors.newVirtualThreadPerTaskExecutor())
        {
            Future<List<TalkgroupCategory>> categoriesFuture = executor.submit(
                    () -> safeList(service.getTalkgroupCategories(systemId)));
            Future<List<Talkgroup>> talkgroupsFuture = executor.submit(
                    () -> safeList(service.getTalkgroups(systemId)));
            Future<List<Site>> sitesFuture = executor.submit(
                    () -> safeList(service.getSites(systemId)));

            return buildSystemDetails(service, decoder, system,
                    awaitFuture(categoriesFuture),
                    awaitFuture(talkgroupsFuture),
                    awaitFuture(sitesFuture));
        }
    }

    private RadioReferenceSystemDetailsDTO buildSystemDetails(RadioReferenceService service,
                                                              RadioReferenceDecoder decoder, System system,
                                                              List<TalkgroupCategory> categories,
                                                              List<Talkgroup> talkgroups,
                                                              List<Site> sites) throws RadioReferenceException
    {
        Map<Integer, CountyInfo> countyInfoCache = new HashMap<>();
        Set<String> aliasedTalkgroups = snapshotExistingTalkgroupAliasKeys(null);

        List<RadioReferenceSiteDTO> siteDtos = new ArrayList<>();

        for(Site site : sites)
        {
            CountyInfo countyInfo = loadCountyInfo(service, site.getCountyId(), countyInfoCache);
            EnrichedSite enrichedSite = new EnrichedSite(site, countyInfo);
            List<RadioReferenceSiteFrequencyDTO> frequencyDtos = safeList(site.getSiteFrequencies()).stream()
                    .filter(frequency -> frequency.getFrequency() > 0.01)
                    .map(frequency -> new RadioReferenceSiteFrequencyDTO(
                            toFrequencyHz(frequency),
                            frequency.getLogicalChannelNumber(),
                            trimToNull(frequency.getChannelId()),
                            trimToNull(frequency.getUse()),
                            isControl(frequency),
                            isAlternate(frequency)))
                    .toList();

            siteDtos.add(new RadioReferenceSiteDTO(
                    site.getSiteId(),
                    trimToNull(enrichedSite.getDescription()),
                    trimToNull(enrichedSite.getCountyName()),
                    trimToNull(enrichedSite.getSystemFormatted()),
                    trimToNull(enrichedSite.getRfssFormatted()),
                    trimToNull(enrichedSite.getSiteFormatted()),
                    trimToNull(site.getModulation()),
                    decoder.isLSM(site),
                    List.copyOf(frequencyDtos)
            ));
        }

        siteDtos.sort(Comparator.comparing(RadioReferenceSiteDTO::siteFormatted,
                Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)));

        Map<Integer, String> categoryNames = categories.stream()
                .collect(Collectors.toMap(TalkgroupCategory::getTalkgroupCategoryId, TalkgroupCategory::getName,
                        (left, right) -> left, HashMap::new));

        List<RadioReferenceTalkgroupDTO> talkgroupDtos = talkgroups.stream()
                .map(talkgroup -> {
                    io.github.dsheirer.alias.id.talkgroup.Talkgroup talkgroupAliasId =
                            decoder.getTalkgroupAliasId(talkgroup, system);
                    String aliasKey = aliasKey(talkgroupAliasId.getProtocol(), talkgroupAliasId.getValue());
                        List<String> tags = decoder.getTags(talkgroup).stream()
                            .filter(tag -> tag != null && trimToNull(tag.getDescription()) != null)
                            .map(Tag::getDescription)
                            .toList();

                    return new RadioReferenceTalkgroupDTO(
                            talkgroup.getTalkgroupId(),
                            decoder.format(talkgroup, system),
                            trimToNull(talkgroup.getAlphaTag()),
                            trimToNull(talkgroup.getDescription()),
                            trimToNull(talkgroup.getMode()),
                            TalkgroupEncryption.lookup(talkgroup.getEncryptionState()).toString(),
                            talkgroup.getTalkgroupCategoryId() > 0 ? talkgroup.getTalkgroupCategoryId() : null,
                            categoryNames.get(talkgroup.getTalkgroupCategoryId()),
                            aliasedTalkgroups.contains(aliasKey),
                            List.copyOf(tags)
                    );
                })
                .sorted(Comparator.comparing(RadioReferenceTalkgroupDTO::formattedValue,
                        Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .toList();

        List<RadioReferenceTalkgroupCategoryDTO> categoryDtos = categories.stream()
            .map(category -> new RadioReferenceTalkgroupCategoryDTO(category.getTalkgroupCategoryId(),
                normalizeReferenceName(category.getName())))
                .sorted(Comparator.comparing(RadioReferenceTalkgroupCategoryDTO::name,
                        Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .toList();

        Type type = decoder.getType(system);
        Flavor flavor = decoder.getFlavor(system);
        Voice voice = decoder.getVoice(system);

        return new RadioReferenceSystemDetailsDTO(
                system.getSystemId(),
                system.getName(),
                type != null ? type.getName() : null,
                flavor != null ? flavor.getName() : null,
                voice != null ? voice.getName() : null,
                decoder.hasSupportedProtocol(system),
                decoder.isHybridMotorolaP25(system),
                decoder.isLTR(system),
                List.copyOf(siteDtos),
                List.copyOf(categoryDtos),
                List.copyOf(talkgroupDtos)
        );
    }

    private System loadRequestedSystem(RadioReferenceService service, Integer stateId, Integer countyId, Integer systemId)
            throws RadioReferenceException
    {
        List<System> systems;

        if(countyId != null)
        {
            CountyInfo countyInfo = service.getCountyInfo(countyId);
            systems = safeList(countyInfo.getSystems());
        }
        else if(stateId != null)
        {
            StateInfo stateInfo = service.getStateInfo(stateId);
            systems = safeList(stateInfo.getSystems());
        }
        else
        {
            throw new BadRequestException("stateId is required to import a RadioReference system");
        }

        return findRequiredById(systems, systemId, System::getSystemId, "systemId");
    }

    private List<Channel> buildChannelsForSite(System system, SystemInformation systemInformation, Site site,
                                               EnrichedSite enrichedSite, RadioReferenceDecoder decoder,
                                               String aliasListName, ChannelMode channelMode,
                                               ChannelGrouping channelGrouping, List<SiteFrequency> frequencies)
    {
        List<Channel> channels = new ArrayList<>();

        if(channelGrouping == ChannelGrouping.SINGLE)
        {
            Channel channel = createChannelTemplate(system, site, enrichedSite, aliasListName,
                    defaultGroupedChannelName(channelMode));
            channel.setDecodeConfiguration(createDecodeConfiguration(adjustDecoderTypeForSite(system, site, decoder),
                    site, systemInformation, decoder));

            if(frequencies.size() == 1)
            {
                SourceConfigTuner sourceConfigTuner = new SourceConfigTuner();
                sourceConfigTuner.setFrequency(toFrequencyHz(frequencies.get(0)));
                channel.setSourceConfiguration(sourceConfigTuner);
            }
            else
            {
                SourceConfigTunerMultipleFrequency sourceConfig = new SourceConfigTunerMultipleFrequency();
                List<Long> frequencyValues = frequencies.stream().map(this::toFrequencyHz).toList();
                sourceConfig.setFrequencies(frequencyValues);
                channel.setSourceConfiguration(sourceConfig);
            }

            channels.add(channel);
            return channels;
        }

        for(SiteFrequency frequency : frequencies)
        {
            Channel channel = createChannelTemplate(system, site, enrichedSite, aliasListName,
                    defaultSingleFrequencyChannelName(frequency));
            channel.setDecodeConfiguration(createDecodeConfiguration(adjustDecoderTypeForSite(system, site, decoder),
                    site, systemInformation, decoder));

            SourceConfigTuner sourceConfigTuner = new SourceConfigTuner();
            sourceConfigTuner.setFrequency(toFrequencyHz(frequency));
            channel.setSourceConfiguration(sourceConfigTuner);
            channels.add(channel);
        }

        return channels;
    }

    private Channel createChannelTemplate(System system, Site site, EnrichedSite enrichedSite, String aliasListName,
                                          String name)
    {
        Channel channel = new Channel(name);
        channel.setUuid(UUID.randomUUID().toString());
        channel.setSystem(trimToNull(system.getName()));
        channel.setSite(describeSite(enrichedSite));
        channel.setAliasListName(aliasListName);
        return channel;
    }

    private DecodeConfiguration createDecodeConfiguration(DecoderType decoderType, Site site,
                                                          SystemInformation systemInformation,
                                                          RadioReferenceDecoder decoder)
    {
        if(decoderType == null)
        {
            return null;
        }

        return switch(decoderType)
        {
            case DMR -> {
                DecodeConfigDMR config = new DecodeConfigDMR();
                List<TimeslotFrequency> timeslotFrequencies = decoder.getTimeslotFrequencies(systemInformation, site);
                config.setTimeslotMap(timeslotFrequencies);
                yield config;
            }
            case P25_PHASE1 -> {
                DecodeConfiguration config = DecoderFactory.getDecodeConfiguration(decoderType);

                if(decoder.isLSM(site) && config instanceof DecodeConfigP25Phase1 phase1)
                {
                    phase1.setModulation(Modulation.CQPSK);
                }

                yield config;
            }
            case P25_PHASE2 -> {
                DecodeConfigP25Phase2 config = new DecodeConfigP25Phase2();
                int nac = parseHex(site != null ? site.getNac() : null);
                int wacn = 0;
                int systemId = 0;

                if(systemInformation != null && systemInformation.getRadioNetworks() != null
                        && !systemInformation.getRadioNetworks().isEmpty())
                {
                    RadioNetwork radioNetwork = systemInformation.getRadioNetworks().get(0);
                    wacn = parseHex(radioNetwork.getWacn());
                    systemId = parseHex(radioNetwork.getSystemId());
                }

                config.setScrambleParameters(new ScrambleParameters(wacn, systemId, nac));
                yield config;
            }
            default -> DecoderFactory.getDecodeConfiguration(decoderType);
        };
    }

    private DecoderType adjustDecoderTypeForSite(System system, Site site, RadioReferenceDecoder decoder)
    {
        DecoderType decoderType = decoder.getDecoderType(system);

        if(decoderType == DecoderType.P25_PHASE2 && site != null && site.getTdmaControlChannel() <= 0)
        {
            return DecoderType.P25_PHASE1;
        }

        return decoderType;
    }

    private List<SiteFrequency> selectImportFrequencies(System system, Site site, RadioReferenceDecoder decoder,
                                                        ChannelMode channelMode)
    {
        List<SiteFrequency> availableFrequencies = safeList(site.getSiteFrequencies()).stream()
                .filter(frequency -> frequency.getFrequency() > 0.01)
                .toList();

        if(availableFrequencies.isEmpty())
        {
            return List.of();
        }

        if(channelMode == ChannelMode.CONTROL && decoder.isHybridMotorolaP25(system))
        {
            // Hybrid Motorola P25 systems use analog control channels — the P25 voice channels
            // are the relevant channels to import when CONTROL mode is requested.  Invert the
            // filter so we select non-control (voice) frequencies rather than the analog control.
            return availableFrequencies.stream().filter(frequency -> !isControl(frequency)).toList();
        }

        return switch(channelMode)
        {
            case CONTROL -> availableFrequencies.stream().filter(this::isControl).toList();
            case CONTROL_AND_ALTERNATES -> {
                List<SiteFrequency> controlAndAlternates = new ArrayList<>();
                controlAndAlternates.addAll(availableFrequencies.stream().filter(this::isControl).toList());
                controlAndAlternates.addAll(availableFrequencies.stream().filter(this::isAlternate).toList());
                yield List.copyOf(controlAndAlternates);
            }
            case ALL -> availableFrequencies;
        };
    }

    private String defaultGroupedChannelName(ChannelMode channelMode)
    {
        return switch(channelMode)
        {
            case CONTROL -> "Control";
            case CONTROL_AND_ALTERNATES -> "Control + Alternates";
            case ALL -> "Site Frequencies";
        };
    }

    private String defaultSingleFrequencyChannelName(SiteFrequency frequency)
    {
        if(frequency.getLogicalChannelNumber() > 0)
        {
            return "LCN " + frequency.getLogicalChannelNumber();
        }

        return String.format(Locale.US, "%.5f MHz", frequency.getFrequency());
    }

    private CountyInfo loadCountyInfo(RadioReferenceService service, int countyId, Map<Integer, CountyInfo> cache)
            throws RadioReferenceException
    {
        if(countyId <= 0 || countyId == 99999)
        {
            return null;
        }

        CountyInfo countyInfo = cache.get(countyId);

        if(countyInfo == null)
        {
            countyInfo = service.getCountyInfo(countyId);
            cache.put(countyId, countyInfo);
        }

        return countyInfo;
    }

    /**
     * Awaits the result of a future, unwrapping checked RadioReferenceException from ExecutionException.
     */
    private static <T> T awaitFuture(Future<T> future) throws RadioReferenceException
    {
        try
        {
            return future.get();
        }
        catch(ExecutionException e)
        {
            Throwable cause = e.getCause();

            if(cause instanceof RadioReferenceException rre)
            {
                throw rre;
            }

            if(cause instanceof RuntimeException re)
            {
                throw re;
            }

            throw new RadioReferenceException(cause != null ? cause.getMessage() : e.getMessage());
        }
        catch(InterruptedException e)
        {
            Thread.currentThread().interrupt();
            throw new RadioReferenceException("Interrupted while loading system details");
        }
    }

    private <T> Integer resolveSelectionId(Integer requestedId, int preferredId, List<T> items,
                                           ToIntFunction<T> idExtractor, boolean fallbackToFirst,
                                           String fieldName)
    {
        if(items.isEmpty())
        {
            return null;
        }

        if(requestedId != null)
        {
            if(containsId(items, idExtractor, requestedId))
            {
                return requestedId;
            }

            throw new BadRequestException("Unknown " + fieldName + ": " + requestedId);
        }

        if(preferredId > 0 && containsId(items, idExtractor, preferredId))
        {
            return preferredId;
        }

        return fallbackToFirst ? idExtractor.applyAsInt(items.get(0)) : null;
    }

    private <T> boolean containsId(List<T> items, ToIntFunction<T> idExtractor, int id)
    {
        for(T item : items)
        {
            if(idExtractor.applyAsInt(item) == id)
            {
                return true;
            }
        }

        return false;
    }

    private <T> void validateRequestedIds(Set<Integer> requestedIds, List<T> items,
                                          ToIntFunction<T> idExtractor, String fieldName)
    {
        for(Integer requestedId : requestedIds)
        {
            if(requestedId != null && !containsId(items, idExtractor, requestedId))
            {
                throw new BadRequestException("Unknown " + fieldName + ": " + requestedId);
            }
        }
    }

    private <T> T findRequiredById(List<T> items, int id, ToIntFunction<T> idExtractor, String fieldName)
    {
        for(T item : items)
        {
            if(idExtractor.applyAsInt(item) == id)
            {
                return item;
            }
        }

        throw new BadRequestException("Unknown " + fieldName + ": " + id);
    }

    private Set<String> snapshotExistingTalkgroupAliasKeys(String aliasListName)
    {
        Set<String> keys = new HashSet<>();
        AtomicReference<List<Alias>> aliasSnapshot = new AtomicReference<>(List.of());

        FxThreadHelper.runAndWait(() ->
                aliasSnapshot.set(List.copyOf(mPlaylistManager.getAliasModel().getAliases())));

        for(Alias alias : aliasSnapshot.get())
        {
            if(aliasListName != null && !aliasListName.equals(alias.getAliasListName()))
            {
                continue;
            }

            for(AliasID aliasId : alias.getAliasIdentifiers())
            {
                if(aliasId instanceof io.github.dsheirer.alias.id.talkgroup.Talkgroup talkgroup)
                {
                    keys.add(aliasKey(talkgroup.getProtocol(), talkgroup.getValue()));
                }
            }
        }

        return keys;
    }

    private Set<String> snapshotExistingChannelFingerprints()
    {
        AtomicReference<List<Channel>> channelSnapshot = new AtomicReference<>(List.of());

        FxThreadHelper.runAndWait(() ->
            channelSnapshot.set(List.copyOf(mPlaylistManager.getChannelModel().getChannels())));

        return channelSnapshot.get()
                .stream()
                .map(this::buildChannelFingerprint)
                .collect(Collectors.toCollection(HashSet::new));
    }

    private String buildChannelFingerprint(Channel channel)
    {
        String decoderType = channel.getDecodeConfiguration() != null && channel.getDecodeConfiguration().getDecoderType() != null
                ? channel.getDecodeConfiguration().getDecoderType().name()
                : "";
        List<Long> frequencies = new ArrayList<>(channel.getFrequencyList());
        frequencies.sort(Long::compareTo);
        String frequencyKey = frequencies.stream().map(String::valueOf).collect(Collectors.joining(","));

        return String.join("|",
                nullToEmpty(channel.getSystem()),
                nullToEmpty(channel.getSite()),
                decoderType,
                frequencyKey);
    }

    private String aliasKey(Protocol protocol, int value)
    {
        return protocol.name() + ":" + value;
    }

    private Set<Integer> toIdSet(List<Integer> ids)
    {
        return ids == null ? Set.of() : new LinkedHashSet<>(ids);
    }

    private RuntimeException translateRadioReferenceException(String action, RadioReferenceException exception)
    {
        if(exception.hasFault())
        {
            Fault fault = exception.getFault();

            if(fault != null && "AUTH".equals(fault.getFaultCode()))
            {
                return new BadRequestException("RadioReference authentication failed. Sign in again.");
            }
        }

        String detail = trimToNull(exception.getMessage());
        if(detail == null)
        {
            detail = "Unknown RadioReference error";
        }

        return new InternalServerException("Unable to " + action + ": " + detail);
    }

    private long toFrequencyHz(SiteFrequency frequency)
    {
        return Math.round(frequency.getFrequency() * 1E6);
    }

    private boolean isControl(SiteFrequency frequency)
    {
        return "d".equals(frequency.getUse());
    }

    private boolean isAlternate(SiteFrequency frequency)
    {
        return "a".equals(frequency.getUse());
    }

    private int parseHex(String value)
    {
        String trimmed = trimToNull(value);

        if(trimmed == null)
        {
            return 0;
        }

        try
        {
            return Integer.parseInt(trimmed, 16);
        }
        catch(NumberFormatException e)
        {
            return 0;
        }
    }

    private ChannelMode parseChannelMode(String value)
    {
        String trimmed = trimToNull(value);

        if(trimmed == null)
        {
            return ChannelMode.CONTROL_AND_ALTERNATES;
        }

        try
        {
            return ChannelMode.valueOf(trimmed.toUpperCase(Locale.ROOT));
        }
        catch(IllegalArgumentException e)
        {
            throw new BadRequestException("Unknown channelMode: " + value);
        }
    }

    private ChannelGrouping parseChannelGrouping(String value)
    {
        String trimmed = trimToNull(value);

        if(trimmed == null)
        {
            return ChannelGrouping.SINGLE;
        }

        try
        {
            return ChannelGrouping.valueOf(trimmed.toUpperCase(Locale.ROOT));
        }
        catch(IllegalArgumentException e)
        {
            throw new BadRequestException("Unknown channelGrouping: " + value);
        }
    }

    private String describeSite(EnrichedSite enrichedSite)
    {
        String description = trimToNull(enrichedSite.getDescription());

        if(description != null)
        {
            return description;
        }

        String countyName = trimToNull(enrichedSite.getCountyName());

        if(countyName != null)
        {
            return countyName;
        }

        return trimToNull(enrichedSite.getSiteFormatted()) != null ? enrichedSite.getSiteFormatted() : "Site";
    }

    private String trimToNull(String value)
    {
        if(value == null)
        {
            return null;
        }

        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String nullToEmpty(String value)
    {
        return value == null ? "" : value;
    }

    static String normalizeReferenceName(String value)
    {
        if(value == null)
        {
            return "";
        }

        String trimmed = value.replace('\u00A0', ' ').strip();
        return trimmed.isEmpty() ? "" : trimmed;
    }

    private <T> List<T> safeList(List<T> values)
    {
        return values == null ? List.of() : List.copyOf(values);
    }
}