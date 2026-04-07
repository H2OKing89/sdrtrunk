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

package io.github.dsheirer.web.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.dsheirer.preference.UserPreferences;
import io.github.dsheirer.preference.web.WebServerPreference;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * Phase 7 security: JWT access-token + {@code httpOnly} refresh-cookie authentication.
 *
 * <p>When auth is enabled every {@code /api/**} request must carry a valid
 * {@code Authorization: Bearer <access_token>} header, except for {@code /api/v1/auth/**}
 * which is always public.  When auth is disabled all requests are permitted — useful for
 * local development.
 *
 * <p>STOMP ({@code /ws/**}), binary WebSocket ({@code /ws/audio}, {@code /ws/spectrum}),
 * and static assets remain intentionally unauthenticated in the LAN-only deployment model.
 */
@Configuration
@EnableWebSecurity
public class JwtSecurityConfig
{
    private static final Logger mLog = LoggerFactory.getLogger(JwtSecurityConfig.class);
    private static final String DISABLED_AUTH_USERNAME = "disabled-auth-user";

    /**
     * Content-Security-Policy applied to all responses.
     *
     * <ul>
     *   <li>{@code default-src 'self'} — baseline: only same-origin resources allowed.</li>
     *   <li>{@code connect-src 'self' ws: wss:} — permits same-origin REST <em>and</em> WebSocket
     *       (STOMP/SockJS, spectrum) regardless of host IP, which is required for LAN deployments
     *       where the browser connects via a local IP address rather than {@code localhost}.</li>
    *   <li>{@code img-src 'self' data: blob: https://*.tile.openstreetmap.org} — allows inline
    *       icons (data URIs), blob-backed images, and the OpenStreetMap tiles used by
    *       {@code MapView}.</li>
     *   <li>{@code media-src 'self' blob:} — allows the audio player to load audio from
     *       same-origin REST endpoints and from {@code blob:} object URLs created by the
     *       frontend when buffering audio chunks.</li>
     *   <li>{@code style-src 'self' 'unsafe-inline'} — required by Tailwind CSS 4 inline styles until
     *       nonce-based style injection is threaded through the build pipeline.</li>
     *   <li>{@code font-src 'self'} — self-hosted fonts only.</li>
     *   <li>{@code object-src 'none'} — blocks Flash / plugin objects.</li>
     *   <li>{@code frame-ancestors 'none'} — equivalent to X-Frame-Options: DENY.</li>
     * </ul>
     */
    // TODO: Replace style-src 'unsafe-inline' with nonce-based style injection once the build
    //       pipeline supports it (Vite plugin needed to propagate the CSP nonce to Tailwind CSS 4).
    static final String CSP_POLICY =
        "default-src 'self'; " +
        "connect-src 'self' ws: wss:; " +
        "img-src 'self' data: blob: https://*.tile.openstreetmap.org; " +
        "media-src 'self' blob:; " +
        "script-src 'self'; " +
        "style-src 'self' 'unsafe-inline'; " +
        "font-src 'self'; " +
        "object-src 'none'; " +
        "frame-ancestors 'none'";

    private final UserPreferences mUserPreferences;
    private final ObjectMapper mObjectMapper;

    public JwtSecurityConfig(UserPreferences userPreferences, ObjectMapper objectMapper)
    {
        mUserPreferences = Objects.requireNonNull(userPreferences, "userPreferences must not be null");
        mObjectMapper = Objects.requireNonNull(objectMapper, "objectMapper must not be null");
    }

    @Bean
    public PasswordEncoder passwordEncoder()
    {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public UserDetailsService userDetailsService(PasswordEncoder encoder)
    {
        WebServerPreference prefs = mUserPreferences.getWebServerPreference();
        String username = prefs.getUsername();
        boolean authEnabled = prefs.isAuthEnabled();

        if(authEnabled)
        {
            if(username == null || username.isBlank())
            {
                throw new IllegalStateException("Missing WebServerPreference username for userDetailsService");
            }
        }
        else if(username == null || username.isBlank())
        {
            username = DISABLED_AUTH_USERNAME;
            mLog.debug("Using default in-memory username '{}' because web auth is disabled", username);
        }

        String storedPasswordHash = prefs.getPasswordHash();
        String passwordOverride = getPasswordOverride();
        String password;

        if(passwordOverride != null && !passwordOverride.isBlank())
        {
            password = encoder.encode(passwordOverride);
        }
        else if(storedPasswordHash != null && !storedPasswordHash.isBlank())
        {
            password = storedPasswordHash;
        }
        else if(authEnabled)
        {
            throw new IllegalStateException("Missing WebServerPreference credentials for userDetailsService: " +
                    "no password hash configured for username '" + username + "'. Set SDRTRUNK_WEB_PASSWORD " +
                    "or configure Web Server credentials before creating the InMemoryUserDetailsManager.");
        }
        else
        {
            password = encoder.encode(UUID.randomUUID().toString());
            mLog.debug("Generated temporary in-memory password for disabled web auth user '{}'", username);
        }

        if(password == null || password.isBlank())
        {
            throw new IllegalStateException("Resolved password was blank in userDetailsService for username '" +
                    username + "'");
        }

        return new InMemoryUserDetailsManager(
                User.withUsername(username)
                    .password(password)
                    .roles("ADMIN")
                    .build());
    }

    /** Exposed so {@link io.github.dsheirer.web.controller.AuthController} can authenticate logins. */
    @Bean
    public AuthenticationManager authenticationManager(UserDetailsService userDetailsService,
                                                        PasswordEncoder passwordEncoder)
    {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        return new ProviderManager(provider);
    }

    @Bean
    public AuthenticationEntryPoint authenticationEntryPoint()
    {
        return (request, response, authException) -> {
            ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED,
                    "Authentication required");
            problemDetail.setTitle("Unauthorized");
            problemDetail.setType(URI.create("urn:sdrtrunk:error:unauthorized"));

            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());

            try
            {
                mObjectMapper.writeValue(response.getWriter(), problemDetail);
            }
            catch(IOException e)
            {
                mLog.warn("Failed to write ProblemDetail unauthorized response", e);

                if(!response.isCommitted())
                {
                    response.resetBuffer();
                    response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                    response.setCharacterEncoding(StandardCharsets.UTF_8.name());

                    try
                    {
                        response.getWriter().write("{\"title\":\"Unauthorized\"}");
                        response.getWriter().flush();
                    }
                    catch(IOException fallbackException)
                    {
                        mLog.warn("Failed to write fallback unauthorized response body", fallbackException);
                    }
                }
            }
        };
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http,
                                            AuthenticationEntryPoint authenticationEntryPoint,
                                            JwtAuthenticationFilter jwtAuthenticationFilter)
        throws Exception
    {
        WebServerPreference prefs = mUserPreferences.getWebServerPreference();

        if(prefs.isAuthEnabled())
        {
            warnIfWebSocketPermitAllOnNonLoopbackBind(prefs);

            http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .headers(h -> h.contentSecurityPolicy(csp -> csp.policyDirectives(CSP_POLICY)))
                .authorizeHttpRequests(authz -> authz
                    // Auth endpoints (login, refresh, logout) are always public.
                    .requestMatchers("/api/v1/auth/**").permitAll()
                    // OpenAPI / Swagger and static assets are always public.
                    .requestMatchers(
                        "/api/v1/swagger-ui/**",
                        "/api/v1/openapi.json",
                        "/v3/api-docs/**",
                        "/swagger-ui/**",
                        "/swagger-ui.html",
                        "/assets/**",
                        "/*.js", "/*.css", "/*.ico", "/*.png", "/*.svg",
                        "/*.woff2", "/*.woff", "/*.ttf",
                        "/index.html", "/",
                        // STOMP/SockJS and binary WebSocket endpoints — intentionally unauthenticated
                        // in the current LAN-only deployment model.  Access tokens are short-lived
                        // (15 min) so the exposure window is minimal.  Do not expose these endpoints
                        // to untrusted networks.
                        "/ws/**"
                    ).permitAll()
                    .requestMatchers("/api/**").authenticated()
                    .anyRequest().permitAll()
                )
                .exceptionHandling(exc -> exc.authenticationEntryPoint(authenticationEntryPoint))
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
        }
        else
        {
            http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .headers(h -> h.contentSecurityPolicy(csp -> csp.policyDirectives(CSP_POLICY)))
                .authorizeHttpRequests(authz -> authz.anyRequest().permitAll());
        }

        return http.build();
    }

    private void warnIfWebSocketPermitAllOnNonLoopbackBind(WebServerPreference prefs)
    {
        String bindAddress = prefs.getBindAddress();
        if(isLoopbackBindAddress(bindAddress))
        {
            return;
        }

        mLog.warn("Web security warning: auth is enabled, bind address '{}' is non-loopback, and '/ws/**' is permitAll. " +
                "Do not expose this service directly to untrusted networks.", bindAddress);
    }

    private static boolean isLoopbackBindAddress(String bindAddress)
    {
        if(bindAddress == null || bindAddress.isBlank())
        {
            return false;
        }

        try
        {
            return InetAddress.getByName(bindAddress.trim()).isLoopbackAddress();
        }
        catch(UnknownHostException e)
        {
            return false;
        }
    }

    // ── Package-private for test use ──────────────────────────────────────────

    String getPasswordOverride()
    {
        return System.getenv("SDRTRUNK_WEB_PASSWORD");
    }
}
