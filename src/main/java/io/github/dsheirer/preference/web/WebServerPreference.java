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

package io.github.dsheirer.preference.web;

import com.google.common.net.InetAddresses;
import io.github.dsheirer.preference.Preference;
import io.github.dsheirer.preference.PreferenceType;
import io.github.dsheirer.sample.Listener;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.prefs.Preferences;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * User preferences for the embedded web / REST API server.
 */
public class WebServerPreference extends Preference
{
    private static final Logger LOGGER = LoggerFactory.getLogger(WebServerPreference.class);
    private static final String ENV_WEB_USERNAME = "SDRTRUNK_WEB_USERNAME";
    private static final String ENV_WEB_PASSWORD = "SDRTRUNK_WEB_PASSWORD";
    private static final String PREF_ENABLED = "web.server.enabled";
    private static final String PREF_PORT = "web.server.port";
    private static final String PREF_BIND_ADDRESS = "web.server.bind.address";
    private static final String PREF_AUTH_ENABLED = "web.server.auth.enabled";
    private static final String PREF_HTTPS_ENABLED = "web.server.https.enabled";
    private static final String PREF_KEYSTORE_PATH = "web.server.keystore.path";
    private static final String PREF_FX_DISPATCH_TIMEOUT_MS = "web.server.fx.dispatch.timeout.ms";
    private static final String PREF_MUTATION_RATE_LIMIT_RPS = "web.server.mutation.rate.limit.rps";
    private static final String PREF_EVENT_BATCH_MS = "web.server.event.batch.ms";

    private static final String PREF_CORS_ALLOWED_ORIGINS = "web.server.cors.allowed.origins";
    private static final String PREF_TRUST_X_FORWARDED_FOR = "web.server.trust.x.forwarded.for";
    private static final String PREF_JWT_SECRET_BASE64 = "web.server.jwt.secret.base64";
    private static final String DEFAULT_CORS_ALLOWED_ORIGINS =
            "http://localhost:5173,http://127.0.0.1:5173";

    private static final int DEFAULT_PORT = 8080;
    private static final String DEFAULT_BIND_ADDRESS = "127.0.0.1";
    private static final long DEFAULT_FX_DISPATCH_TIMEOUT_MS = 2000L;
    private static final int DEFAULT_MUTATION_RATE_LIMIT_RPS = 10;
    private static final int DEFAULT_EVENT_BATCH_MS = 100;

    private final Preferences mPreferences = Preferences.userNodeForPackage(WebServerPreference.class);

    public WebServerPreference(Listener<PreferenceType> updateListener)
    {
        super(updateListener);
    }

    @Override
    public PreferenceType getPreferenceType()
    {
        return PreferenceType.WEB_SERVER;
    }

    /** Whether the web server is enabled. Defaults to false in GUI mode.
     *  Can be force-enabled for development via {@code -Dsdrtrunk.web.enabled=true}. */
    public boolean isEnabled()
    {
        String sysProp = System.getProperty("sdrtrunk.web.enabled");
        if(sysProp != null)
        {
            return Boolean.parseBoolean(sysProp);
        }
        return mPreferences.getBoolean(PREF_ENABLED, false);
    }

    public void setEnabled(boolean enabled)
    {
        mPreferences.putBoolean(PREF_ENABLED, enabled);
        notifyPreferenceUpdated();
    }

    /** TCP port the server binds to. Default: 8080. */
    public int getPort()
    {
        String sysProp = System.getProperty("sdrtrunk.web.port");
        if(sysProp != null)
        {
            try
            {
                int parsedPort = Integer.parseInt(sysProp);
                if(parsedPort < 0 || parsedPort > 65535)
                {
                    LOGGER.warn("Invalid sdrtrunk.web.port override: '{}' (out of range) — falling back to stored preference",
                            parsedPort);
                }
                else
                {
                    return parsedPort;
                }
            }
            catch(NumberFormatException e)
            {
                LOGGER.warn("Invalid sdrtrunk.web.port override: '{}' — falling back to stored preference",
                        sysProp, e);
            }
        }

        return mPreferences.getInt(PREF_PORT, DEFAULT_PORT);
    }

    public void setPort(int port)
    {
        if(port < 0 || port > 65535)
        {
            throw new IllegalArgumentException("port must be between 0 and 65535, got: " + port);
        }
        if(port > 0 && port < 1024)
        {
            LOGGER.warn("Web server port {} is a privileged port (< 1024); binding may require elevated privileges", port);
        }
        mPreferences.putInt(PREF_PORT, port);
        notifyPreferenceUpdated();
    }

    /** Network interface to bind. Default: "127.0.0.1" (localhost-only). */
    public String getBindAddress()
    {
        return mPreferences.get(PREF_BIND_ADDRESS, DEFAULT_BIND_ADDRESS);
    }

    public void setBindAddress(String bindAddress)
    {
        if(bindAddress == null || bindAddress.isBlank())
        {
            throw new IllegalArgumentException("Bind address must not be blank");
        }

        String literalAddress = bindAddress.trim();

        try
        {
            InetAddresses.forString(literalAddress);
        }
        catch(IllegalArgumentException e)
        {
            throw new IllegalArgumentException("Invalid literal IP bind address: " + bindAddress, e);
        }

        mPreferences.put(PREF_BIND_ADDRESS, literalAddress);
        notifyPreferenceUpdated();
    }

    /** Whether HTTP Basic authentication is required. Default: true. */
    public boolean isAuthEnabled()
    {
        String sysProp = System.getProperty("sdrtrunk.web.auth.enabled");
        if(sysProp != null)
        {
            return Boolean.parseBoolean(sysProp);
        }

        return mPreferences.getBoolean(PREF_AUTH_ENABLED, true);
    }

    public void setAuthEnabled(boolean authEnabled)
    {
        mPreferences.putBoolean(PREF_AUTH_ENABLED, authEnabled);
        notifyPreferenceUpdated();
    }

    /** Admin username supplied via {@value #ENV_WEB_USERNAME}. */
    public String getUsername()
    {
        return getTrimmedEnvironmentVariable(ENV_WEB_USERNAME);
    }

    /** Admin password supplied via {@value #ENV_WEB_PASSWORD}. */
    public String getPassword()
    {
        return getTrimmedEnvironmentVariable(ENV_WEB_PASSWORD);
    }

    /** Whether HTTPS/TLS is enabled. Default: false. */
    public boolean isHttpsEnabled()
    {
        return mPreferences.getBoolean(PREF_HTTPS_ENABLED, false);
    }

    public void setHttpsEnabled(boolean httpsEnabled)
    {
        mPreferences.putBoolean(PREF_HTTPS_ENABLED, httpsEnabled);
        notifyPreferenceUpdated();
    }

    /** Path to the JKS/PKCS12 keystore for HTTPS. */
    public String getKeystorePath()
    {
        return mPreferences.get(PREF_KEYSTORE_PATH, "");
    }

    public void setKeystorePath(String keystorePath)
    {
        mPreferences.put(PREF_KEYSTORE_PATH, keystorePath == null ? "" : keystorePath);
        notifyPreferenceUpdated();
    }

    /**
     * Maximum milliseconds to wait for a JavaFX-thread dispatch to complete before returning 503.
     * Default: 2000 ms.
     */
    public long getFxDispatchTimeoutMs()
    {
        return mPreferences.getLong(PREF_FX_DISPATCH_TIMEOUT_MS, DEFAULT_FX_DISPATCH_TIMEOUT_MS);
    }

    public void setFxDispatchTimeoutMs(long timeoutMs)
    {
        if(timeoutMs <= 0)
        {
            throw new IllegalArgumentException("fxDispatchTimeoutMs must be > 0, got: " + timeoutMs);
        }
        mPreferences.putLong(PREF_FX_DISPATCH_TIMEOUT_MS, timeoutMs);
        notifyPreferenceUpdated();
    }

    /**
     * Token-bucket rate limit on mutation endpoints (POST/PUT/DELETE), in requests/second per IP.
     * Default: 10.
     */
    public int getMutationRateLimitRps()
    {
        return mPreferences.getInt(PREF_MUTATION_RATE_LIMIT_RPS, DEFAULT_MUTATION_RATE_LIMIT_RPS);
    }

    public void setMutationRateLimitRps(int rps)
    {
        if(rps <= 0)
        {
            throw new IllegalArgumentException("mutationRateLimitRps must be > 0, got: " + rps);
        }
        mPreferences.putInt(PREF_MUTATION_RATE_LIMIT_RPS, rps);
        notifyPreferenceUpdated();
    }

    /**
     * Batch window in milliseconds for non-call STOMP event topics.
     * Default: 100 ms. Set to 0 to flush immediately.
     */
    public int getEventBatchMs()
    {
        return mPreferences.getInt(PREF_EVENT_BATCH_MS, DEFAULT_EVENT_BATCH_MS);
    }

    public void setEventBatchMs(int batchMs)
    {
        if(batchMs < 0)
        {
            throw new IllegalArgumentException("eventBatchMs must be >= 0, got: " + batchMs);
        }
        mPreferences.putInt(PREF_EVENT_BATCH_MS, batchMs);
        notifyPreferenceUpdated();
    }

    private static String getTrimmedEnvironmentVariable(String name)
    {
        String value = System.getenv(name);

        if(value == null)
        {
            return null;
        }

        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /**
     * Comma-separated list of origins permitted for CORS and STOMP WebSocket.
     * Can be stored in preferences; defaults to dev-server origins.
     */
    public String getCorsAllowedOrigins()
    {
        return mPreferences.get(PREF_CORS_ALLOWED_ORIGINS, DEFAULT_CORS_ALLOWED_ORIGINS);
    }

    public void setCorsAllowedOrigins(String origins)
    {
        if(origins == null || origins.isBlank())
        {
            throw new IllegalArgumentException("corsAllowedOrigins must not be null or blank");
        }
        List<String> validOrigins = new ArrayList<>();
        for(String raw : origins.split(","))
        {
            String origin = raw.trim();
            if(origin.isEmpty())
            {
                continue;
            }
            if(origin.equals("*"))
            {
                throw new IllegalArgumentException(
                        "Wildcard CORS origin '*' is not permitted; remove it or replace it with explicit origins");
            }
            java.net.URI uri;
            try
            {
                uri = java.net.URI.create(origin);
            }
            catch(IllegalArgumentException e)
            {
                throw new IllegalArgumentException("Invalid CORS origin URL: '" + origin + "'", e);
            }
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if(scheme == null || host == null)
            {
                throw new IllegalArgumentException(
                        "Invalid CORS origin (missing scheme or host): '" + origin + "'");
            }
            if(!scheme.equalsIgnoreCase("http") && !scheme.equalsIgnoreCase("https"))
            {
                throw new IllegalArgumentException(
                        "Invalid CORS origin scheme (must be http or https): '" + origin + "'");
            }
            if(uri.getUserInfo() != null)
            {
                throw new IllegalArgumentException(
                        "Invalid CORS origin (userinfo is not permitted): '" + origin + "'");
            }
            if(uri.getQuery() != null)
            {
                throw new IllegalArgumentException(
                        "Invalid CORS origin (query string is not permitted): '" + origin + "'");
            }
            if(uri.getFragment() != null)
            {
                throw new IllegalArgumentException(
                        "Invalid CORS origin (fragment is not permitted): '" + origin + "'");
            }
            String path = uri.getPath();
            if(path != null && !path.isEmpty() && !path.equals("/"))
            {
                throw new IllegalArgumentException(
                        "Invalid CORS origin (path is not permitted in a browser origin): '" + origin + "'");
            }
            // Normalise to canonical origin: scheme://host[:port] (no trailing slash)
            int port = uri.getPort();
            String canonical = scheme.toLowerCase() + "://" + host + (port != -1 ? ":" + port : "");
            validOrigins.add(canonical);
        }
        if(validOrigins.isEmpty())
        {
            throw new IllegalArgumentException("No valid CORS origins remained after filtering");
        }
        mPreferences.put(PREF_CORS_ALLOWED_ORIGINS, String.join(",", validOrigins));
        notifyPreferenceUpdated();
    }

    /**
     * Whether the server is behind a trusted reverse proxy and may rely on the
     * {@code X-Forwarded-For} header for client IP resolution (e.g. rate limiting).
     * Defaults to {@code false} — set to {@code true} only when the server is
     * behind a reverse proxy that scrubs and rewrites this header.
     */
    public boolean isTrustXForwardedFor()
    {
        return mPreferences.getBoolean(PREF_TRUST_X_FORWARDED_FOR, false);
    }

    public void setTrustXForwardedFor(boolean trustXForwardedFor)
    {
        mPreferences.putBoolean(PREF_TRUST_X_FORWARDED_FOR, trustXForwardedFor);
        notifyPreferenceUpdated();
    }

    /**
     * Base64-encoded 256-bit HMAC secret used to sign and verify JWT tokens.
     *
     * <p>Resolution order:
     * <ol>
     *   <li>Environment variable {@code SDRTRUNK_WEB_JWT_SECRET} (Base64-encoded bytes)</li>
     *   <li>Stored preference {@code web.server.jwt.secret.base64}</li>
     *   <li>Auto-generated: a fresh 32-byte secret is generated via {@link SecureRandom},
     *       Base64-encoded, persisted to the preferences store, and returned.</li>
     * </ol>
     */
    public String getJwtSecretBase64()
    {
        String envVar = System.getenv("SDRTRUNK_WEB_JWT_SECRET");
        if(envVar != null && !envVar.isBlank())
        {
            String trimmed = envVar.trim();
            validateJwtSecretBase64(trimmed, "SDRTRUNK_WEB_JWT_SECRET");
            return trimmed;
        }

        String stored = mPreferences.get(PREF_JWT_SECRET_BASE64, "");
        if(!stored.isBlank())
        {
            try
            {
                validateJwtSecretBase64(stored, PREF_JWT_SECRET_BASE64);
                return stored;
            }
            catch(IllegalArgumentException e)
            {
                LOGGER.warn("Stored JWT secret in '{}' is invalid; regenerating a fresh 32-byte secret",
                        PREF_JWT_SECRET_BASE64, e);
            }
        }

        String generated = generateJwtSecretBase64();
        mPreferences.put(PREF_JWT_SECRET_BASE64, generated);
        LOGGER.info("Generated and persisted a new JWT signing secret");
        return generated;
    }

    public void setJwtSecretBase64(String secretBase64)
    {
        if(secretBase64 == null || secretBase64.isBlank())
        {
            throw new IllegalArgumentException("jwtSecretBase64 must not be null or blank");
        }
        String trimmed = secretBase64.trim();
        validateJwtSecretBase64(trimmed, "jwtSecretBase64");

        mPreferences.put(PREF_JWT_SECRET_BASE64, trimmed);
        notifyPreferenceUpdated();
    }

    private static void validateJwtSecretBase64(String secretBase64, String source)
    {
        byte[] decoded;
        try
        {
            decoded = Base64.getDecoder().decode(secretBase64);
        }
        catch(IllegalArgumentException e)
        {
            throw new IllegalArgumentException(source + " must be valid Base64-encoded data", e);
        }

        if(decoded.length != 32)
        {
            throw new IllegalArgumentException(source + " must decode to exactly 32 bytes (256 bits)");
        }
    }

    private static String generateJwtSecretBase64()
    {
        byte[] secretBytes = new byte[32];
        new SecureRandom().nextBytes(secretBytes);
        return Base64.getEncoder().encodeToString(secretBytes);
    }
}
