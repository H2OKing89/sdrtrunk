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
import java.security.SecureRandom;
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
import org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/**
 * Manages the lifecycle of the embedded Spring Boot web server.
 *
 * <p>Spring Boot is started on a daemon thread so it does not prevent JVM exit.  If startup
 * fails for any reason (port conflict, classpath issue, etc.) the exception is caught and
 * logged; sdrtrunk continues running in Swing-only mode without crashing.
 *
 * <p>On first launch with no password configured a random 16-character password is generated,
 * printed once to stdout/log, and its bcrypt hash is persisted in {@link WebServerPreference}.
 */
@SpringBootApplication(
    scanBasePackageClasses = {WebServerManager.class, JwtSecurityConfig.class},
    exclude = {SecurityAutoConfiguration.class, UserDetailsServiceAutoConfiguration.class}
)
public class WebServerManager
{
    private static final Logger mLog = LoggerFactory.getLogger(WebServerManager.class);
    private static final String PASSWORD_CHARS =
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789!@#$%^&*";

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

        ensurePasswordConfigured(prefs);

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
        props.setProperty("springdoc.swagger-ui.path", "/api/v1/swagger-ui");
        // CORS allowed origins (injected into WebConfiguration and WebSocketConfiguration via @Value)
        // Normalise CORS origins: trim whitespace around each entry before persisting
        String normalisedOrigins = java.util.Arrays.stream(prefs.getCorsAllowedOrigins().split(","))
                .map(String::trim)
                .collect(java.util.stream.Collectors.joining(","));
        props.setProperty("web.cors.allowed-origins", normalisedOrigins);
        return props;
    }

    /**
     * Ensures a bcrypt-hashed password is stored in preferences.  If none is configured yet,
     * generates a random 16-character password, logs it once, and persists its hash.
     */
    private void ensurePasswordConfigured(WebServerPreference prefs)
    {
        if(!prefs.isAuthEnabled())
        {
            return;
        }

        String passwordOverride = System.getenv("SDRTRUNK_WEB_PASSWORD");
        if(passwordOverride != null && !passwordOverride.isBlank())
        {
            mLog.info("Web server password supplied via environment variable override");
            return;
        }

        String hash = prefs.getPasswordHash();
        if(hash != null && !hash.isBlank())
        {
            return; // already configured
        }

        String password = generateRandomPassword(16);
        String bcryptHash = new BCryptPasswordEncoder().encode(password);
        prefs.setPasswordHash(bcryptHash);

        // Print once to stdout so the operator can pick it up from the console or log file
        String banner = "\n" +
                "╔══════════════════════════════════════════════════════╗\n" +
                "║  sdrtrunk web console — first-launch credentials     ║\n" +
                "║                                                      ║\n" +
                "║  Username : " + padRight(prefs.getUsername(), 40) + "║\n" +
                "║  Password : " + padRight(password, 40) + "║\n" +
                "║                                                      ║\n" +
                "║  This message will NOT appear again.                 ║\n" +
                "║  Change the password in Settings → Web Server.       ║\n" +
                "╚══════════════════════════════════════════════════════╝";

            mLog.warn("First-launch web console credentials generated — change the password in Settings \u2192 Web Server.");
        System.out.println(banner); // also stdout for headless deployments
    }

    private static String generateRandomPassword(int length)
    {
        SecureRandom rng = new SecureRandom();
        StringBuilder sb = new StringBuilder(length);
        for(int i = 0; i < length; i++)
        {
            sb.append(PASSWORD_CHARS.charAt(rng.nextInt(PASSWORD_CHARS.length())));
        }
        return sb.toString();
    }

    private static String padRight(String s, int n)
    {
        if(s == null) s = "";
        return String.format("%-" + n + "s", s);
    }
}
