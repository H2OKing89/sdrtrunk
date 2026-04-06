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

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.dsheirer.preference.UserPreferences;
import io.github.dsheirer.preference.web.WebServerPreference;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.header.HeaderWriterFilter;
import org.springframework.security.web.header.writers.ContentSecurityPolicyHeaderWriter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class JwtSecurityConfigTest
{
    @Test
    void userDetailsService_throwsClearExceptionWhenAuthEnabledAndHashMissing()
    {
        UserPreferences userPreferences = mock(UserPreferences.class);
        WebServerPreference prefs = mock(WebServerPreference.class);
        when(userPreferences.getWebServerPreference()).thenReturn(prefs);
        when(prefs.getUsername()).thenReturn("admin");
        when(prefs.getPasswordHash()).thenReturn("");
        when(prefs.isAuthEnabled()).thenReturn(true);

        JwtSecurityConfig config = newConfig(userPreferences, null);

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> config.userDetailsService(config.passwordEncoder()));

        assertTrue(exception.getMessage().contains("WebServerPreference"));
        assertTrue(exception.getMessage().contains("admin"));
    }

    @Test
    void userDetailsService_usesPasswordOverrideWhenPresent()
    {
        UserPreferences userPreferences = mock(UserPreferences.class);
        WebServerPreference prefs = mock(WebServerPreference.class);
        when(userPreferences.getWebServerPreference()).thenReturn(prefs);
        when(prefs.getUsername()).thenReturn("admin");
        when(prefs.getPasswordHash()).thenReturn("");

        JwtSecurityConfig config = newConfig(userPreferences, "ci-password");
        PasswordEncoder encoder = config.passwordEncoder();

        UserDetailsService userDetailsService = config.userDetailsService(encoder);
        String encodedPassword = userDetailsService.loadUserByUsername("admin").getPassword();

        assertTrue(encoder.matches("ci-password", encodedPassword));
    }

    @Test
    void userDetailsService_generatesTemporaryPasswordWhenAuthDisabledAndHashMissing()
    {
        UserPreferences userPreferences = mock(UserPreferences.class);
        WebServerPreference prefs = mock(WebServerPreference.class);
        when(userPreferences.getWebServerPreference()).thenReturn(prefs);
        when(prefs.getUsername()).thenReturn("admin");
        when(prefs.getPasswordHash()).thenReturn("");
        when(prefs.isAuthEnabled()).thenReturn(false);

        JwtSecurityConfig config = newConfig(userPreferences, null);

        UserDetailsService userDetailsService = config.userDetailsService(config.passwordEncoder());
        String encodedPassword = userDetailsService.loadUserByUsername("admin").getPassword();

        assertNotNull(encodedPassword);
        assertFalse(encodedPassword.isBlank());
        assertTrue(encodedPassword.startsWith("$2"));
    }

    @Test
    void userDetailsService_usesDefaultUsernameWhenAuthDisabledAndUsernameBlank()
    {
        UserPreferences userPreferences = mock(UserPreferences.class);
        WebServerPreference prefs = mock(WebServerPreference.class);
        when(userPreferences.getWebServerPreference()).thenReturn(prefs);
        when(prefs.getUsername()).thenReturn("   ");
        when(prefs.getPasswordHash()).thenReturn("");
        when(prefs.isAuthEnabled()).thenReturn(false);

        JwtSecurityConfig config = newConfig(userPreferences, null);

        UserDetailsService userDetailsService = config.userDetailsService(config.passwordEncoder());
        String encodedPassword = userDetailsService.loadUserByUsername("disabled-auth-user").getPassword();

        assertNotNull(encodedPassword);
        assertFalse(encodedPassword.isBlank());
    }

    @Test
    void authenticationEntryPoint_writesProblemDetailJson() throws Exception
    {
        UserPreferences userPreferences = mock(UserPreferences.class);
        WebServerPreference prefs = mock(WebServerPreference.class);
        when(userPreferences.getWebServerPreference()).thenReturn(prefs);

        ObjectMapper objectMapper = newObjectMapper();
        JwtSecurityConfig config = newConfig(userPreferences, null);
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        config.authenticationEntryPoint().commence(request, response, new BadCredentialsException("bad credentials"));

        JsonNode body = objectMapper.readTree(response.getContentAsString());
        String contentType = response.getContentType();

        assertEquals(401, response.getStatus());
        assertNotNull(contentType);
        assertTrue(contentType.startsWith(MediaType.APPLICATION_PROBLEM_JSON_VALUE));
        assertEquals("Unauthorized", body.get("title").asText());
        assertEquals("Authentication required", body.get("detail").asText());
        assertEquals(401, body.get("status").asInt());
        assertEquals("urn:sdrtrunk:error:unauthorized", body.get("type").asText());
        // JWT security does not set WWW-Authenticate: Basic — confirm the old Basic header is gone.
        assertFalse(response.containsHeader("WWW-Authenticate"));
    }

    @Test
    void cspPolicy_containsRequiredDirectives()
    {
        String policy = JwtSecurityConfig.CSP_POLICY;

        assertTrue(policy.contains("default-src 'self'"), "CSP must set default-src 'self'");
        assertTrue(policy.contains("connect-src 'self' ws: wss:"), "CSP must permit ws: and wss: for WebSocket");
        assertTrue(policy.contains("img-src 'self' data: blob: https://*.tile.openstreetmap.org"),
                "CSP must permit OpenStreetMap tile images used by MapView");
        assertTrue(policy.contains("media-src 'self' blob:"), "CSP must permit blob: media for audio player");
        assertTrue(policy.contains("script-src 'self'"), "CSP must restrict scripts to same-origin");
        assertTrue(policy.contains("object-src 'none'"), "CSP must block plugin objects");
        assertTrue(policy.contains("frame-ancestors 'none'"), "CSP must block framing");
    }

    @Test
    void cspHeaderWriter_emitsConfiguredPolicy() throws Exception
    {
        ContentSecurityPolicyHeaderWriter cspWriter =
                new ContentSecurityPolicyHeaderWriter(JwtSecurityConfig.CSP_POLICY);
        HeaderWriterFilter filter = new HeaderWriterFilter(java.util.List.of(cspWriter));

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/dashboard");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, new MockFilterChain());

        assertEquals(JwtSecurityConfig.CSP_POLICY, response.getHeader("Content-Security-Policy"));
    }

    private static JwtSecurityConfig newConfig(UserPreferences userPreferences, String passwordOverride)
    {
        return new JwtSecurityConfig(userPreferences, newObjectMapper())
        {
            @Override
            String getPasswordOverride()
            {
                return passwordOverride;
            }
        };
    }

    private static ObjectMapper newObjectMapper()
    {
        return Jackson2ObjectMapperBuilder.json().build();
    }
}
