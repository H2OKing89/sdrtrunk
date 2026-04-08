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

package io.github.dsheirer.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import io.github.dsheirer.controller.channel.ChannelProcessingManager;
import io.github.dsheirer.icon.IconModel;
import io.github.dsheirer.map.MapService;
import io.github.dsheirer.playlist.PlaylistManager;
import io.github.dsheirer.preference.UserPreferences;
import io.github.dsheirer.settings.SettingsManager;
import io.github.dsheirer.source.tuner.manager.TunerManager;
import io.github.dsheirer.web.bridge.WebAudioService;
import io.github.dsheirer.web.bridge.WebEventBridgeService;
import io.github.dsheirer.web.bridge.WebLogBuffer;
import io.github.dsheirer.web.bridge.WebMapBridgeService;
import io.github.dsheirer.web.bridge.WebSignalBridgeService;
import io.github.dsheirer.web.bridge.WebSpectralService;
import io.github.dsheirer.web.controller.AliasController;
import io.github.dsheirer.web.controller.CalibrationController;
import io.github.dsheirer.web.controller.AuthController;
import io.github.dsheirer.web.controller.DiagnosticsController;
import io.github.dsheirer.web.controller.EventController;
import io.github.dsheirer.web.controller.MapController;
import io.github.dsheirer.web.controller.RecordingController;
import io.github.dsheirer.web.controller.SpectrumController;
import io.github.dsheirer.web.controller.AudioController;
import io.github.dsheirer.web.controller.BroadcastController;
import io.github.dsheirer.web.controller.ChannelController;
import io.github.dsheirer.web.controller.ChannelMapController;
import io.github.dsheirer.web.controller.IconController;
import io.github.dsheirer.web.controller.JmbeController;
import io.github.dsheirer.web.controller.PlaylistController;
import io.github.dsheirer.web.controller.PreferenceController;
import io.github.dsheirer.web.controller.SystemController;
import io.github.dsheirer.web.controller.TunerController;
import io.github.dsheirer.web.service.AliasService;
import io.github.dsheirer.web.service.AudioService;
import io.github.dsheirer.web.service.CalibrationService;
import io.github.dsheirer.web.service.BroadcastService;
import io.github.dsheirer.web.service.ChannelMapService;
import io.github.dsheirer.web.service.ChannelService;
import io.github.dsheirer.web.service.DiagnosticsService;
import io.github.dsheirer.web.service.EventService;
import io.github.dsheirer.web.service.IconService;
import io.github.dsheirer.web.service.IntegrationService;
import io.github.dsheirer.web.service.JmbeService;
import io.github.dsheirer.web.service.MapEntityService;
import io.github.dsheirer.web.service.MessageRecordingService;
import io.github.dsheirer.web.service.PlaylistService;
import io.github.dsheirer.web.service.PreferenceService;
import io.github.dsheirer.web.service.RecordingService;
import io.github.dsheirer.web.service.SystemService;
import io.github.dsheirer.web.service.TunerService;
import io.github.dsheirer.web.exception.GlobalExceptionHandler;
import io.github.dsheirer.web.security.JwtAuthenticationFilter;
import io.github.dsheirer.web.security.JwtService;
import io.github.dsheirer.web.security.MutationRateLimiter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.apache.catalina.connector.Connector;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.boot.tomcat.servlet.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.CorsRegistration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Spring @Configuration that creates all service facade and controller beans and configures
 * CORS, static file serving, and SPA fallback routing.
 */
@Configuration
public class WebConfiguration implements WebMvcConfigurer
{
    private static final Logger LOGGER = LoggerFactory.getLogger(WebConfiguration.class);
    private static final String WEB_LOG_BUFFER_NAME = "WebLogBuffer";
    // 1 000 ms is an intentionally conservative recovery value — 10× the WebServerPreference
    // default of 100 ms — so that preference corruption results in lower event throughput
    // rather than a configuration error that goes unnoticed.  In normal operation the 100 ms
    // value stored in WebServerPreference is used; this constant is only reached when the
    // stored value is invalid (≤ 0).
    private static final long DEFAULT_EVENT_BATCH_MS = 1_000L;

    private final UserPreferences mUserPreferences;

    public WebConfiguration(UserPreferences userPreferences)
    {
        mUserPreferences = userPreferences;
    }

    // ── Service facades ───────────────────────────────────────────────────────

    @Bean
    public ChannelProcessingManager channelProcessingManager(PlaylistManager playlistManager)
    {
        return playlistManager.getChannelProcessingManager();
    }

    @Bean
    public SystemService systemService(PlaylistManager playlistManager,
                                       TunerManager tunerManager,
                                       UserPreferences userPreferences)
    {
        return new SystemService(playlistManager, tunerManager, userPreferences);
    }

    @Bean
    public ChannelService channelService(PlaylistManager playlistManager,
                                         ChannelProcessingManager channelProcessingManager)
    {
        return new ChannelService(playlistManager, channelProcessingManager);
    }

    @Bean
    public TunerService tunerService(TunerManager tunerManager, UserPreferences userPreferences)
    {
        return new TunerService(tunerManager, userPreferences);
    }

    @Bean
    public EventService eventService(ChannelProcessingManager channelProcessingManager)
    {
        return new EventService(channelProcessingManager);
    }

    @Bean
    public AliasService aliasService(PlaylistManager playlistManager)
    {
        return new AliasService(playlistManager);
    }

    @Bean
    public IntegrationService integrationService(PlaylistManager playlistManager,
                                                 UserPreferences userPreferences)
    {
        return new IntegrationService(playlistManager, userPreferences);
    }

    @Bean
    public ChannelMapService channelMapService(PlaylistManager playlistManager)
    {
        return new ChannelMapService(playlistManager);
    }

    @Bean
    public MapEntityService mapEntityService(MapService mapService,
                                             PlaylistManager playlistManager,
                                             IconModel iconModel,
                                             SettingsManager settingsManager)
    {
        return new MapEntityService(mapService, playlistManager, iconModel, settingsManager);
    }

    @Bean
    public BroadcastService broadcastService(PlaylistManager playlistManager)
    {
        return new BroadcastService(playlistManager);
    }

    @Bean
    public PlaylistService playlistService(PlaylistManager playlistManager,
                                           UserPreferences userPreferences)
    {
        return new PlaylistService(playlistManager, userPreferences);
    }

    @Bean
    public JmbeService jmbeService(UserPreferences userPreferences, SimpMessagingTemplate messaging)
    {
        return new JmbeService(userPreferences, messaging);
    }

    @Bean
    public RecordingService recordingService(UserPreferences userPreferences)
    {
        return new RecordingService(userPreferences);
    }

    @Bean
    public MessageRecordingService messageRecordingService()
    {
        return new MessageRecordingService();
    }

    @Bean
    public WebLogBuffer webLogBuffer()
    {
        WebLogBuffer buffer = new WebLogBuffer();
        buffer.setName(WEB_LOG_BUFFER_NAME);
        buffer.start();
        // Attach to root logger so all application log output is captured.
        ch.qos.logback.classic.Logger rootLogger =
                (ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
        rootLogger.addAppender(buffer);
        return buffer;
    }

    /**
     * Detaches the {@link WebLogBuffer} appender from the root Logback logger and stops it
     * during Spring context shutdown to prevent log events from being dispatched to a
     * stopped appender after the application context closes.
     */
    @jakarta.annotation.PreDestroy
    public void detachWebLogBuffer()
    {
        // Look up the bean if the field is not directly accessible here
        ch.qos.logback.classic.Logger rootLogger =
                (ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
        ch.qos.logback.core.Appender<?> appender = rootLogger.getAppender(WEB_LOG_BUFFER_NAME);
        if(appender != null)
        {
            rootLogger.detachAppender(WEB_LOG_BUFFER_NAME);
            appender.stop();
        }
        else
        {
            LOGGER.warn("Expected Logback appender '{}' was not attached during shutdown", WEB_LOG_BUFFER_NAME);
        }
    }

    @Bean
    public DiagnosticsService diagnosticsService(UserPreferences userPreferences,
                                                  ChannelProcessingManager channelProcessingManager,
                                                  TunerManager tunerManager,
                                                  WebLogBuffer webLogBuffer)
    {
        return new DiagnosticsService(userPreferences, channelProcessingManager, tunerManager, webLogBuffer);
    }

    @Bean
    public IconService iconService(IconModel iconModel)
    {
        return new IconService(iconModel);
    }

    @Bean
    public PreferenceService preferenceService(UserPreferences userPreferences)
    {
        return new PreferenceService(userPreferences);
    }

    @Bean
    public AudioService audioService(UserPreferences userPreferences)
    {
        return new AudioService(userPreferences);
    }

    @Bean
    public CalibrationService calibrationService(UserPreferences userPreferences)
    {
        return new CalibrationService(userPreferences);
    }

    // ── REST controllers ──────────────────────────────────────────────────────

    @Bean
    public SystemController systemController(SystemService systemService,
                                             MutationRateLimiter mutationRateLimiter)
    {
        return new SystemController(systemService, mutationRateLimiter);
    }

    @Bean
    public ChannelController channelController(ChannelService channelService,
                                               MutationRateLimiter mutationRateLimiter)
    {
        return new ChannelController(channelService, mutationRateLimiter);
    }

    @Bean
    public TunerController tunerController(TunerService tunerService, MutationRateLimiter mutationRateLimiter)
    {
        return new TunerController(tunerService, mutationRateLimiter);
    }

    @Bean
    public EventController eventController(EventService eventService)
    {
        return new EventController(eventService);
    }

    @Bean
    public MutationRateLimiter mutationRateLimiter(UserPreferences userPreferences)
    {
        return new MutationRateLimiter(userPreferences);
    }

    @Bean
    public AliasController aliasController(AliasService aliasService, MutationRateLimiter mutationRateLimiter)
    {
        return new AliasController(aliasService, mutationRateLimiter);
    }

    @Bean
    public ChannelMapController channelMapController(ChannelMapService channelMapService,
                                                     MutationRateLimiter mutationRateLimiter)
    {
        return new ChannelMapController(channelMapService, mutationRateLimiter);
    }

    @Bean
    public MapController mapController(MapEntityService mapEntityService,
                                       MutationRateLimiter mutationRateLimiter,
                                       WebMapBridgeService webMapBridgeService)
    {
        return new MapController(mapEntityService, mutationRateLimiter, webMapBridgeService);
    }

    @Bean
    public BroadcastController broadcastController(BroadcastService broadcastService,
                                                   MutationRateLimiter mutationRateLimiter)
    {
        return new BroadcastController(broadcastService, mutationRateLimiter);
    }

    @Bean
    public PlaylistController playlistController(PlaylistService playlistService,
                                                 MutationRateLimiter mutationRateLimiter)
    {
        return new PlaylistController(playlistService, mutationRateLimiter);
    }

    @Bean
    public JmbeController jmbeController(JmbeService jmbeService,
                                         MutationRateLimiter mutationRateLimiter)
    {
        return new JmbeController(jmbeService, mutationRateLimiter);
    }

    @Bean
    public RecordingController recordingController(RecordingService recordingService,
                                                   MessageRecordingService messageRecordingService,
                                                   MutationRateLimiter mutationRateLimiter)
    {
        return new RecordingController(recordingService, messageRecordingService, mutationRateLimiter);
    }

    @Bean
    public DiagnosticsController diagnosticsController(DiagnosticsService diagnosticsService,
                                                       MutationRateLimiter mutationRateLimiter)
    {
        return new DiagnosticsController(diagnosticsService, mutationRateLimiter);
    }

    @Bean
    public IconController iconController(IconService iconService, MutationRateLimiter mutationRateLimiter)
    {
        return new IconController(iconService, mutationRateLimiter);
    }

    @Bean
    public PreferenceController preferenceController(PreferenceService preferenceService,
                                                    MutationRateLimiter mutationRateLimiter)
    {
        return new PreferenceController(preferenceService, mutationRateLimiter);
    }

    @Bean
    public AudioController audioController(AudioService audioService, WebAudioService webAudioService,
                                            MutationRateLimiter mutationRateLimiter)
    {
        return new AudioController(audioService, webAudioService, mutationRateLimiter);
    }

    @Bean
    public CalibrationController calibrationController(CalibrationService calibrationService,
                                                       SimpMessagingTemplate messaging,
                                                       MutationRateLimiter mutationRateLimiter)
    {
        return new CalibrationController(calibrationService, messaging, mutationRateLimiter);
    }

    // ── Real-time event bridge ─────────────────────────────────────────────────

    @Bean
    public WebEventBridgeService webEventBridgeService(ChannelProcessingManager channelProcessingManager,
                                                       PlaylistManager playlistManager,
                                                       TunerManager tunerManager,
                                                       SystemService systemService,
                                                       TunerService tunerService,
                                                       RecordingService recordingService,
                                                       SimpMessagingTemplate messaging,
                                                       UserPreferences userPreferences)
    {
        long batchMs = DEFAULT_EVENT_BATCH_MS;
        var webPrefs = userPreferences.getWebServerPreference();
        if(webPrefs != null)
        {
            long configured = webPrefs.getEventBatchMs();
            if(configured > 0)
            {
                batchMs = configured;
            }
            else if(configured == 0)
            {
                // Explicitly allow zero to disable batching and publish decode events immediately.
                batchMs = 0;
                LOGGER.info("WebConfiguration: getEventBatchMs() returned 0; batchMs=0 disables event batching");
            }
            else
            {
                LOGGER.warn("WebConfiguration: getEventBatchMs() returned {}; batchMs must be >= 0. "
                        + "Using default {}ms", configured, DEFAULT_EVENT_BATCH_MS);
            }
        }
        else
        {
            LOGGER.warn("WebServerPreference not available; using default eventBatchMs {}ms", DEFAULT_EVENT_BATCH_MS);
        }
        LOGGER.debug("Using eventBatchMs={}ms", batchMs);
        return new WebEventBridgeService(channelProcessingManager, playlistManager, tunerManager,
            systemService, tunerService, recordingService, messaging, batchMs);
    }

    @Bean
    public WebAudioService webAudioService(ChannelProcessingManager channelProcessingManager,
                                           UserPreferences userPreferences)
    {
        return new WebAudioService(channelProcessingManager, userPreferences);
    }

    @Bean
    public WebSpectralService webSpectralService(TunerManager tunerManager)
    {
        return new WebSpectralService(tunerManager);
    }

    @Bean
    public WebSignalBridgeService webSignalBridgeService(ChannelProcessingManager channelProcessingManager,
                                                         SimpMessagingTemplate messaging)
    {
        return new WebSignalBridgeService(channelProcessingManager, messaging);
    }

    @Bean
    public WebMapBridgeService webMapBridgeService(MapService mapService,
                                                   MapEntityService mapEntityService,
                                                   SimpMessagingTemplate messaging)
    {
        return new WebMapBridgeService(mapService, mapEntityService, messaging);
    }

    @Bean
    public SpectrumController spectrumController(TunerManager tunerManager, WebSpectralService webSpectralService)
    {
        return new SpectrumController(tunerManager, webSpectralService);
    }

    // ── Exception handler ─────────────────────────────────────────────────────

    @Bean
    public GlobalExceptionHandler globalExceptionHandler()
    {
        return new GlobalExceptionHandler();
    }

    // ── JWT auth infrastructure ───────────────────────────────────────────────

    @Bean
    public JwtService jwtService(UserPreferences userPreferences)
    {
        return new JwtService(userPreferences);
    }

    @Bean
    public JwtAuthenticationFilter jwtAuthenticationFilter(JwtService jwtService)
    {
        return new JwtAuthenticationFilter(jwtService);
    }

    @Bean
    public AuthController authController(JwtService jwtService,
                                         AuthenticationManager authenticationManager,
                                         MutationRateLimiter mutationRateLimiter)
    {
        return new AuthController(jwtService, authenticationManager, mutationRateLimiter);
    }

    // ── Tomcat connector — allow percent-encoded slashes in path variables ────
    // Tuner IDs contain literal '/' (e.g. "RTL-2832/R828D 00000001"); without this
    // Tomcat 10 rejects the %2F-encoded form with HTTP 400 before Spring sees the request.

    @Bean
    public WebServerFactoryCustomizer<TomcatServletWebServerFactory> tomcatEncodedSlashCustomizer()
    {
        return factory -> factory.addConnectorCustomizers(
                (Connector connector) -> connector.setEncodedSolidusHandling("passthrough")
        );
    }

    @Bean
    public ObjectMapper objectMapper()
    {
        return JsonMapper.builder()
                .findAndAddModules()
                .build();
    }

    // ── CORS ──────────────────────────────────────────────────────────────────

    @Override
    public void addCorsMappings(CorsRegistry registry)
    {
        String rawOrigins = mUserPreferences.getWebServerPreference().getCorsAllowedOrigins();
        String[] origins = CorsOriginParser.parseAllowedOrigins(rawOrigins);

        CorsRegistration registration = registry.addMapping("/api/**")
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                .allowCredentials(true);

        if(origins.length > 0)
        {
            registration.allowedOriginPatterns(origins);
        }
        else
        {
            throw new IllegalStateException(
                    "WebConfiguration.addCorsMappings: web.server.cors.allowed.origins='" + rawOrigins
                    + "' produced no valid origins for /api/**; update the saved web server preference");
        }
    }

    // ── Static files + SPA fallback ───────────────────────────────────────────

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry)
    {
        registry.addResourceHandler("/assets/**")
                .addResourceLocations("classpath:/static/assets/");
        registry.addResourceHandler("/*.js", "/*.css", "/*.ico", "/*.png", "/*.svg",
                        "/*.woff2", "/*.woff", "/*.ttf")
                .addResourceLocations("classpath:/static/");
    }

    /**
     * SPA fallback: forward non-API, non-asset GET requests to index.html so React Router
     * deep-links work when the browser loads a URL directly.
     *
     * <p>The regex excludes:
     * <ul>
     *   <li>The {@code api}, {@code assets}, {@code ws} and {@code swagger-ui} top-level prefixes</li>
     *   <li>Paths whose last segment contains a file extension (so static assets fall through
     *       to the resource handler)</li>
     * </ul>
     *
     * <p>@RequestMapping handlers are evaluated before view controllers in Spring MVC
     * (order 0 vs order 1), so /api/** routes are always handled by their @RestController.
     */
    @Override
    public void addViewControllers(ViewControllerRegistry registry)
    {
        registry.addViewController("/").setViewName("forward:/index.html");
        // Regex: not any path starting with api/assets/ws/swagger-ui AND no file extension
        // Uses prefix-based negative lookaheads so routes like "api-docs" or "api/v1/..." are
        // also excluded, not just the exact segment "api".
        final String noApiNoFile =
            "^(?!api(/|$)|assets(/|$)|ws(/|$)|swagger-ui(/|$))(?!.*\\.[^/]+$).+";
        registry.addViewController("/{path:" + noApiNoFile + "}")
                .setViewName("forward:/index.html");
        registry.addViewController("/{path:" + noApiNoFile + "}/**")
                .setViewName("forward:/index.html");
    }
}
