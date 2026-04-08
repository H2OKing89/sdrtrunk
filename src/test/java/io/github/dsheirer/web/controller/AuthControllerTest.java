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

package io.github.dsheirer.web.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.dsheirer.preference.UserPreferences;
import io.github.dsheirer.preference.web.WebServerPreference;
import io.github.dsheirer.web.exception.GlobalExceptionHandler;
import io.github.dsheirer.web.security.JwtService;
import io.github.dsheirer.web.security.MutationRateLimiter;
import jakarta.servlet.http.Cookie;
import java.security.SecureRandom;
import java.util.Base64;
import org.mockito.ArgumentCaptor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthControllerTest
{
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private JwtService mJwtService;
    private AuthenticationManager mMockAuthenticationManager;
    private MutationRateLimiter mMockMutationRateLimiter;
    private MockMvc mMvc;

    @BeforeEach
    void setUp()
    {
        // Use a real JwtService with a fresh ephemeral secret so token assertions are meaningful.
        byte[] keyBytes = new byte[32];
        new SecureRandom().nextBytes(keyBytes);
        String secret = Base64.getEncoder().encodeToString(keyBytes);

        WebServerPreference prefs = mock(WebServerPreference.class);
        when(prefs.getJwtSecretBase64()).thenReturn(secret);

        UserPreferences userPreferences = mock(UserPreferences.class);
        when(userPreferences.getWebServerPreference()).thenReturn(prefs);

        mJwtService = new JwtService(userPreferences);
        mMockAuthenticationManager = mock(AuthenticationManager.class);
        mMockMutationRateLimiter = mock(MutationRateLimiter.class);
        when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(true);

        GlobalExceptionHandler exceptionHandler = new GlobalExceptionHandler();

        mMvc = MockMvcBuilders
                .standaloneSetup(new AuthController(mJwtService, mMockAuthenticationManager,
                        mMockMutationRateLimiter))
                .setControllerAdvice(exceptionHandler)
                .build();
    }

    // ── POST /api/v1/auth/token ───────────────────────────────────────────────

    @Test
    void login_validCredentials_returns200WithAccessTokenAndRefreshCookie() throws Exception
    {
        when(mMockAuthenticationManager.authenticate(any()))
                .thenReturn(new UsernamePasswordAuthenticationToken("admin", null));

        mMvc.perform(post("/api/v1/auth/token")
                .contentType(MediaType.APPLICATION_JSON_VALUE)
                .content("{\"username\":\"admin\",\"password\":\"secret\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isString())
                .andExpect(jsonPath("$.expiresIn").value(JwtService.ACCESS_TOKEN_EXPIRY_MS / 1_000))
                .andExpect(cookie().exists(AuthController.REFRESH_COOKIE_NAME))
                .andExpect(cookie().httpOnly(AuthController.REFRESH_COOKIE_NAME, true))
                .andExpect(cookie().maxAge(AuthController.REFRESH_COOKIE_NAME,
                        (int)(JwtService.REFRESH_TOKEN_EXPIRY_MS / 1_000)))
                .andExpect(cookie().path(AuthController.REFRESH_COOKIE_NAME,
                        AuthController.REFRESH_COOKIE_PATH));

        ArgumentCaptor<Authentication> authenticationCaptor = ArgumentCaptor.forClass(Authentication.class);
        verify(mMockAuthenticationManager, times(1)).authenticate(authenticationCaptor.capture());
        assertEquals("admin", authenticationCaptor.getValue().getPrincipal());
        assertEquals("secret", authenticationCaptor.getValue().getCredentials());
    }

    @Test
    void login_invalidCredentials_returns401ProblemDetail() throws Exception
    {
        doThrow(new BadCredentialsException("bad credentials"))
                .when(mMockAuthenticationManager).authenticate(any());

        mMvc.perform(post("/api/v1/auth/token")
                .contentType(MediaType.APPLICATION_JSON_VALUE)
                .content("{\"username\":\"admin\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.detail").value("Invalid username or password"));
    }

    @Test
    void login_missingUsername_returns400() throws Exception
    {
        mMvc.perform(post("/api/v1/auth/token")
                .contentType(MediaType.APPLICATION_JSON_VALUE)
                .content("{\"username\":\"\",\"password\":\"secret\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void login_missingPassword_returns400() throws Exception
    {
        mMvc.perform(post("/api/v1/auth/token")
                .contentType(MediaType.APPLICATION_JSON_VALUE)
                .content("{\"username\":\"admin\",\"password\":\"\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void login_rateLimited_returns429ProblemDetail() throws Exception
    {
        when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(false);

        mMvc.perform(post("/api/v1/auth/token")
                .contentType(MediaType.APPLICATION_JSON_VALUE)
                .content("{\"username\":\"admin\",\"password\":\"secret\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.detail").value("Authentication rate limit exceeded"));
    }

    // ── POST /api/v1/auth/refresh ─────────────────────────────────────────────

    @Test
    void refresh_validCookie_returns200WithNewAccessToken() throws Exception
    {
        String refreshToken = mJwtService.generateRefreshToken("admin");

        mMvc.perform(post("/api/v1/auth/refresh")
                .cookie(new Cookie(AuthController.REFRESH_COOKIE_NAME, refreshToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isString())
                .andExpect(jsonPath("$.expiresIn").value(JwtService.ACCESS_TOKEN_EXPIRY_MS / 1_000));
    }

    @Test
    void refresh_noCookie_returns401() throws Exception
    {
        mMvc.perform(post("/api/v1/auth/refresh"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void refresh_accessTokenInRefreshCookie_returns401() throws Exception
    {
        // Submitting an access token where a refresh token is expected should be rejected.
        String accessToken = mJwtService.generateAccessToken("admin");

        mMvc.perform(post("/api/v1/auth/refresh")
                .cookie(new Cookie(AuthController.REFRESH_COOKIE_NAME, accessToken)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void refresh_rateLimited_returns429() throws Exception
    {
        when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(false);

        mMvc.perform(post("/api/v1/auth/refresh"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.detail").value("Authentication rate limit exceeded"));
    }

    // ── POST /api/v1/auth/query-token ────────────────────────────────────────

    @Test
    void queryToken_withAccessToken_returnsShortLivedQueryToken() throws Exception
    {
        String accessToken = mJwtService.generateAccessToken("admin");

        String responseBody = mMvc.perform(post("/api/v1/auth/query-token")
                        .header("Authorization", "Bearer " + accessToken)
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isString())
                .andExpect(jsonPath("$.expiresIn").value(JwtService.QUERY_TOKEN_EXPIRY_MS / 1_000))
                .andReturn()
                .getResponse()
                .getContentAsString();

        String queryToken = OBJECT_MAPPER.readTree(responseBody).get("accessToken").asText();
        assertTrue(mJwtService.isQueryToken(queryToken));
        assertFalse(mJwtService.isAccessToken(queryToken));
    }

    @Test
    void queryToken_withoutAuthorizationHeader_returns401() throws Exception
    {
        mMvc.perform(post("/api/v1/auth/query-token")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void queryToken_withRefreshToken_returns401() throws Exception
    {
        String refreshToken = mJwtService.generateRefreshToken("admin");

        mMvc.perform(post("/api/v1/auth/query-token")
                        .header("Authorization", "Bearer " + refreshToken)
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void queryToken_withMalformedToken_returns401() throws Exception
    {
        mMvc.perform(post("/api/v1/auth/query-token")
                        .header("Authorization", "Bearer not-a-jwt")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Invalid access token"));
    }

        @Test
        void queryToken_rateLimited_returns429() throws Exception
        {
                when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(false);

                mMvc.perform(post("/api/v1/auth/query-token")
                                                .header("Authorization", "Bearer ignored")
                                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isTooManyRequests())
                                .andExpect(jsonPath("$.detail").value("Authentication rate limit exceeded"));
        }

    // ── POST /api/v1/auth/logout ──────────────────────────────────────────────

    @Test
    void logout_clearsCookieAndReturns204() throws Exception
    {
        mMvc.perform(post("/api/v1/auth/logout"))
                .andExpect(status().isNoContent())
                .andExpect(cookie().maxAge(AuthController.REFRESH_COOKIE_NAME, 0));
    }

        @Test
        void logout_rateLimited_returns429() throws Exception
        {
                when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(false);

                mMvc.perform(post("/api/v1/auth/logout"))
                                .andExpect(status().isTooManyRequests());
        }
}
