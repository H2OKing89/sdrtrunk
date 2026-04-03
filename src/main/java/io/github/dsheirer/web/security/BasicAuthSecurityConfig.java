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

import io.github.dsheirer.preference.UserPreferences;
import io.github.dsheirer.preference.web.WebServerPreference;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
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
    private final UserPreferences mUserPreferences;

    public BasicAuthSecurityConfig(UserPreferences userPreferences)
    {
        mUserPreferences = userPreferences;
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
        String passwordOverride = System.getenv("SDRTRUNK_WEB_PASSWORD");
        String password = (passwordOverride != null && !passwordOverride.isBlank())
            ? encoder.encode(passwordOverride)
            : prefs.getPasswordHash();

        // If no hash is stored yet WebServerManager will have already generated + stored one.
        // Use the stored hash directly unless a plaintext development override was supplied.
        return new InMemoryUserDetailsManager(
                User.withUsername(prefs.getUsername())
                .password(password)
                    .roles("ADMIN")
                    .build());
    }

    @Bean
    public AuthenticationEntryPoint authenticationEntryPoint()
    {
        return (request, response, authException) -> {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType("application/json");
            response.getWriter().write("{\"status\":401,\"error\":\"Unauthorized\"}");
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
                    // OpenAPI / Swagger and SPA static files are always public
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
                        "/login", "/dashboard", "/dashboard/**",
                        "/channels", "/channels/**",
                        "/tuners", "/tuners/**",
                        "/aliases", "/aliases/**",
                        "/diagnostics",
                        // STOMP/SockJS WebSocket endpoint — intentionally unauthenticated in the
                        // current LAN-only deployment model because SockJS polling does not carry
                        // the per-request Basic Auth header reliably enough for the existing setup.
                        // Do not expose this endpoint to untrusted networks without a proper
                        // STOMP-level authentication interceptor or a stronger auth scheme.
                        "/ws/**"
                    ).permitAll()
                    .anyRequest().authenticated()
                )
                .httpBasic(basic -> basic.authenticationEntryPoint(authenticationEntryPoint));
        }
        else
        {
            http
                .csrf(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(authz -> authz.anyRequest().permitAll());
        }

        return http.build();
    }
}
