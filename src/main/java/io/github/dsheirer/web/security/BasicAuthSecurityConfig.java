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
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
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

/**
 * Phase 1 security: HTTP Basic authentication with bcrypt-hashed password stored in
 * {@link WebServerPreference}.  When auth is disabled in preferences all API paths are
 * permitted without credentials — useful for local development.
 *
 * The full JWT access-token + httpOnly refresh-cookie design is the Phase 7 target.
 */
@Configuration
@EnableWebSecurity
public class BasicAuthSecurityConfig
{
    private static final Logger mLog = LoggerFactory.getLogger(BasicAuthSecurityConfig.class);
    private static final String DISABLED_AUTH_USERNAME = "disabled-auth-user";

    private final UserPreferences mUserPreferences;
    private final ObjectMapper mObjectMapper;

    public BasicAuthSecurityConfig(UserPreferences userPreferences, ObjectMapper objectMapper)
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

        // SDRTRUNK_WEB_PASSWORD (env var) supplies a plaintext password for CI/development use.
        // In production the password is stored as a BCrypt hash in WebServerPreference and read
        // directly. If auth is enabled and neither source is populated, fail fast with a clear
        // configuration error instead of constructing a user with a blank password.
        return new InMemoryUserDetailsManager(
                User.withUsername(username)
                    .password(password)
                    .roles("ADMIN")
                    .build());
    }

    String getPasswordOverride()
    {
        return System.getenv("SDRTRUNK_WEB_PASSWORD");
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
            response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Basic realm=\"sdrtrunk\"");
            mObjectMapper.writeValue(response.getWriter(), problemDetail);
        };
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, AuthenticationEntryPoint authenticationEntryPoint)
        throws Exception
    {
        WebServerPreference prefs = mUserPreferences.getWebServerPreference();

        if(prefs.isAuthEnabled())
        {
            http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(authz -> authz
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
                        // STOMP/SockJS WebSocket endpoint — intentionally unauthenticated in the
                        // current LAN-only deployment model because SockJS polling does not carry
                        // the per-request Basic Auth header reliably enough for the existing setup.
                        // Do not expose this endpoint to untrusted networks without a proper
                        // STOMP-level authentication interceptor or a stronger auth scheme.
                        "/ws/**"
                    ).permitAll()
                    .requestMatchers("/api/**").authenticated()
                    .anyRequest().permitAll()
                )
                .httpBasic(basic -> basic.authenticationEntryPoint(authenticationEntryPoint));
        }
        else
        {
            http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(authz -> authz.anyRequest().permitAll());
        }

        return http.build();
    }
}
