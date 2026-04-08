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

import io.github.dsheirer.icon.IconModel;
import io.github.dsheirer.map.MapService;
import io.github.dsheirer.monitor.ResourceMonitor;
import io.github.dsheirer.playlist.PlaylistManager;
import io.github.dsheirer.preference.UserPreferences;
import io.github.dsheirer.preference.web.WebServerPreference;
import io.github.dsheirer.settings.SettingsManager;
import io.github.dsheirer.source.tuner.manager.TunerManager;
import io.github.dsheirer.web.security.JwtSecurityConfig;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * Manages the lifecycle of the embedded Spring Boot web server.
 *
 * <p>Spring Boot is started on a daemon thread so it does not prevent JVM exit.  If startup
 * fails for any reason (port conflict, classpath issue, etc.) the exception is caught and
 * logged; sdrtrunk continues running in Swing-only mode without crashing.
 */
@SpringBootApplication(
    scanBasePackageClasses = {WebServerManager.class, JwtSecurityConfig.class},
    exclude = {SecurityAutoConfiguration.class, UserDetailsServiceAutoConfiguration.class}
)
public class WebServerManager
{
    private static final Logger mLog = LoggerFactory.getLogger(WebServerManager.class);

    private final PlaylistManager mPlaylistManager;
    private final TunerManager mTunerManager;
    private final UserPreferences mUserPreferences;
    private final ResourceMonitor mResourceMonitor;
    private final IconModel mIconModel;
    private final MapService mMapService;
    private final SettingsManager mSettingsManager;

    private final AtomicReference<ConfigurableApplicationContext> mContextRef = new AtomicReference<>();
    private volatile Thread mServerThread;

    public WebServerManager(PlaylistManager playlistManager,
                             TunerManager tunerManager,
                             UserPreferences userPreferences,
                             ResourceMonitor resourceMonitor,
                             IconModel iconModel,
                             MapService mapService,
                             SettingsManager settingsManager)
    {
        mPlaylistManager = Objects.requireNonNull(playlistManager, "playlistManager must not be null");
        mTunerManager = Objects.requireNonNull(tunerManager, "tunerManager must not be null");
        mUserPreferences = Objects.requireNonNull(userPreferences, "userPreferences must not be null");
        mResourceMonitor = Objects.requireNonNull(resourceMonitor, "resourceMonitor must not be null");
        mIconModel = Objects.requireNonNull(iconModel, "iconModel must not be null");
        mMapService = Objects.requireNonNull(mapService, "mapService must not be null");
        mSettingsManager = Objects.requireNonNull(settingsManager, "settingsManager must not be null");
    }

    /**
     * Starts the embedded Spring Boot server on a daemon thread.  Returns immediately; the
     * server boots asynchronously.  Call {@link #stop()} during application shutdown.
     */
    public synchronized void start()
    {
        WebServerPreference prefs = mUserPreferences.getWebServerPreference();

        if(!prefs.isEnabled())
        {
            mLog.info("Web server is disabled in preferences — skipping startup");
            return;
        }

        if((mServerThread != null && mServerThread.isAlive()) || mContextRef.get() != null)
        {
            mLog.info("Web server start requested while an embedded server is already running or starting — skipping duplicate startup");
            return;
        }

        if(!hasConfiguredCredentials(prefs))
        {
            return;
        }

        mServerThread = new Thread(() -> {
            try
            {
                mLog.info("Starting embedded web server on {}:{}", prefs.getBindAddress(), prefs.getPort());

                SpringApplication app = new SpringApplication(WebServerManager.class);
                app.addInitializers(new ServiceBeanInitializer(
                    mPlaylistManager, mTunerManager, mUserPreferences, mResourceMonitor, mIconModel,
                    mMapService, mSettingsManager));
                app.setDefaultProperties(buildProperties(prefs));

                mContextRef.set(app.run());
                mLog.info("Web server started — http://{}:{}/", prefs.getBindAddress(), prefs.getPort());
            }
            catch(Exception e)
            {
                mLog.error("Web server failed to start — sdrtrunk will continue in Swing-only mode. " +
                        "Cause: {}", e.getMessage(), e);
            }
        }, "web-server-startup");

        mServerThread.setDaemon(true);
        mServerThread.start();
    }

    /**
     * Stops the embedded Spring Boot server gracefully.
     */
    public synchronized void stop()
    {
        ConfigurableApplicationContext ctx = mContextRef.getAndSet(null);
        if(ctx != null)
        {
            mLog.info("Stopping web server ...");
            ExecutorService closeExecutor = Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "web-server-stop");
                t.setDaemon(true);
                return t;
            });
            Future<?> closeFuture = closeExecutor.submit(ctx::close);
            closeExecutor.shutdown();

            try
            {
                closeFuture.get(5, TimeUnit.SECONDS);
                mLog.info("Web server stopped.");
            }
            catch(TimeoutException e)
            {
                closeFuture.cancel(true);
                mLog.warn("Timed out waiting for web server context shutdown");
            }
            catch(InterruptedException e)
            {
                Thread.currentThread().interrupt();
                closeFuture.cancel(true);
                mLog.warn("Interrupted while stopping web server context", e);
            }
            catch(ExecutionException e)
            {
                mLog.warn("Error while stopping web server context", e.getCause());
            }
            finally
            {
                closeExecutor.shutdownNow();
            }
        }

        Thread t = mServerThread;
        if(t != null && t.isAlive())
        {
            try
            {
                t.join(5_000L);
            }
            catch(InterruptedException e)
            {
                Thread.currentThread().interrupt();
                mLog.warn("Interrupted while waiting for web server thread to stop");
            }
        }
        mServerThread = null;
    }

    // ── Private helpers ───────────────────────────────────────────────────────

    private java.util.Properties buildProperties(WebServerPreference prefs)
    {
        java.util.Properties props = new java.util.Properties();
        props.setProperty("server.port", String.valueOf(prefs.getPort()));
        props.setProperty("server.address", prefs.getBindAddress());
        // Disable Spring Boot's default banner
        props.setProperty("spring.main.banner-mode", "off");
        // Disable JMX to avoid conflicts with the desktop app
        props.setProperty("spring.jmx.enabled", "false");
        // Static resources served from classpath:/static/
        props.setProperty("spring.web.resources.static-locations", "classpath:/static/");
        // SpringDoc OpenAPI path
        props.setProperty("springdoc.api-docs.path", "/api/v1/openapi.json");
        props.setProperty("springdoc.api-docs.enabled", "true");
        // Keep JSON as the default documented response type; binary endpoints declare produces explicitly.
        props.setProperty("springdoc.default-produces-media-type", "application/json");
        props.setProperty("springdoc.swagger-ui.enabled", "true");
        props.setProperty("springdoc.swagger-ui.path", "/api/v1/swagger-ui");
        // Spring 7's default PathPatternParser rejects the existing SPA fallback regex; keep the
        // established routing behavior during the Boot 4 migration until the fallback is rewritten.
        props.setProperty("spring.mvc.pathmatch.matching-strategy", "ant_path_matcher");
        // Normalize CORS origins once so all web CORS layers consume the same value.
        String normalisedOrigins = CorsOriginParser.normalizeAllowedOrigins(prefs.getCorsAllowedOrigins());
        props.setProperty("web.cors.allowed-origins", normalisedOrigins);
        return props;
    }

    private boolean hasConfiguredCredentials(WebServerPreference prefs)
    {
        if(!prefs.isAuthEnabled())
        {
            return true;
        }

        String username = prefs.getUsername();
        String password = prefs.getPassword();

        if(username != null && !username.isBlank() && password != null && !password.isBlank())
        {
            return true;
        }

        mLog.error("Web auth is enabled, but SDRTRUNK_WEB_USERNAME and SDRTRUNK_WEB_PASSWORD must both be set. Refusing to start the embedded web server.");
        return false;
    }
}
