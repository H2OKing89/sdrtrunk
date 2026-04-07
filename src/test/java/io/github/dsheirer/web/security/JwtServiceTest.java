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
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Date;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class JwtServiceTest
{
    private JwtService mJwtService;
    private byte[] mKeyBytes;

    @BeforeEach
    void setUp()
    {
        // Generate a fresh 256-bit secret for each test.
        mKeyBytes = new byte[32];
        new SecureRandom().nextBytes(mKeyBytes);
        String secret = Base64.getEncoder().encodeToString(mKeyBytes);

        WebServerPreference prefs = mock(WebServerPreference.class);
        when(prefs.getJwtSecretBase64()).thenReturn(secret);

        UserPreferences userPreferences = mock(UserPreferences.class);
        when(userPreferences.getWebServerPreference()).thenReturn(prefs);

        mJwtService = new JwtService(userPreferences);
    }

    // ──────────────────── access token ────────────────────

    @Test
    void generateAccessToken_producesNonBlankToken()
    {
        String token = mJwtService.generateAccessToken("admin");
        assertNotNull(token);
        assertFalse(token.isBlank());
    }

    @Test
    void generateAccessToken_rejectsNullUsername()
    {
        assertThrows(NullPointerException.class, () -> mJwtService.generateAccessToken(null));
    }

    @Test
    void generateAccessToken_rejectsBlankUsername()
    {
        assertThrows(IllegalArgumentException.class, () -> mJwtService.generateAccessToken(""));
        assertThrows(IllegalArgumentException.class, () -> mJwtService.generateAccessToken("   "));
    }

    @Test
    void generateAccessToken_roundTrip_extractsCorrectUsername()
    {
        String token = mJwtService.generateAccessToken("admin");
        assertEquals("admin", mJwtService.extractUsername(token));
    }

    @Test
    void generateAccessToken_validateToken_returnsClaims()
    {
        String token = mJwtService.generateAccessToken("testuser");
        Claims claims = assertDoesNotThrow(() -> mJwtService.validateToken(token));
        assertEquals("testuser", claims.getSubject());
        assertEquals("sdrtrunk", claims.getIssuer());
    }

    @Test
    void isAccessToken_returnsTrueForAccessToken()
    {
        String token = mJwtService.generateAccessToken("admin");
        assertTrue(mJwtService.isAccessToken(token));
    }

    @Test
    void isAccessToken_returnsFalseForRefreshToken()
    {
        String refreshToken = mJwtService.generateRefreshToken("admin");
        assertFalse(mJwtService.isAccessToken(refreshToken));
    }

    // ──────────────────── refresh token ───────────────────

    @Test
    void generateRefreshToken_roundTrip_extractsCorrectUsername()
    {
        String token = mJwtService.generateRefreshToken("admin");
        assertEquals("admin", mJwtService.extractUsername(token));
        Claims claims = assertDoesNotThrow(() -> mJwtService.validateToken(token));
        assertEquals("sdrtrunk", claims.getIssuer());
    }

    @Test
    void generateRefreshToken_rejectsNullUsername()
    {
        assertThrows(NullPointerException.class, () -> mJwtService.generateRefreshToken(null));
    }

    @Test
    void generateRefreshToken_rejectsBlankUsername()
    {
        assertThrows(IllegalArgumentException.class, () -> mJwtService.generateRefreshToken(""));
        assertThrows(IllegalArgumentException.class, () -> mJwtService.generateRefreshToken("   "));
    }

    @Test
    void generateQueryToken_isRecognizedAsQueryTokenOnly()
    {
        String queryToken = mJwtService.generateQueryToken("admin");
        assertTrue(mJwtService.isQueryToken(queryToken));
        assertFalse(mJwtService.isAccessToken(queryToken));
        assertFalse(mJwtService.isRefreshToken(queryToken));
    }

    @Test
    void generateQueryToken_rejectsNullUsername()
    {
        assertThrows(NullPointerException.class, () -> mJwtService.generateQueryToken(null));
    }

    @Test
    void generateQueryToken_rejectsBlankUsername()
    {
        assertThrows(IllegalArgumentException.class, () -> mJwtService.generateQueryToken(""));
        assertThrows(IllegalArgumentException.class, () -> mJwtService.generateQueryToken("   "));
    }

    @Test
    void isRefreshToken_returnsTrueForRefreshToken()
    {
        String token = mJwtService.generateRefreshToken("admin");
        assertTrue(mJwtService.isRefreshToken(token));
    }

    @Test
    void isRefreshToken_returnsFalseForAccessToken()
    {
        String accessToken = mJwtService.generateAccessToken("admin");
        assertFalse(mJwtService.isRefreshToken(accessToken));
    }

    // ──────────────────── invalid tokens ──────────────────

    @Test
    void validateToken_throwsOnTamperedToken()
    {
        String token = mJwtService.generateAccessToken("admin");
        String tampered = token.substring(0, token.length() - 4) + "XXXX";
        assertThrows(JwtException.class, () -> mJwtService.validateToken(tampered));
    }

    @Test
    void validateToken_throwsOnTokenSignedWithDifferentSecret()
    {
        // Build a second service with a different secret.
        byte[] otherKeyBytes = new byte[32];
        new SecureRandom().nextBytes(otherKeyBytes);
        String otherSecret = Base64.getEncoder().encodeToString(otherKeyBytes);

        WebServerPreference otherPrefs = mock(WebServerPreference.class);
        when(otherPrefs.getJwtSecretBase64()).thenReturn(otherSecret);
        UserPreferences otherUserPreferences = mock(UserPreferences.class);
        when(otherUserPreferences.getWebServerPreference()).thenReturn(otherPrefs);

        JwtService otherService = new JwtService(otherUserPreferences);
        String foreignToken = otherService.generateAccessToken("admin");

        assertThrows(JwtException.class, () -> mJwtService.validateToken(foreignToken));
    }

    @Test
    void validateToken_throwsOnMalformedToken()
    {
        assertThrows(JwtException.class, () -> mJwtService.validateToken("not.a.jwt"));
    }

    @Test
    void isAccessToken_returnsFalseOnMalformedToken()
    {
        // Cannot easily fast-forward time, but we can verify the method returns false on garbage.
        assertFalse(mJwtService.isAccessToken("garbage.token.value"));
    }

    @Test
    void isRefreshToken_returnsFalseOnMalformedToken()
    {
        assertFalse(mJwtService.isRefreshToken("garbage.token.value"));
    }

    @Test
    void isQueryToken_returnsFalseOnMalformedToken()
    {
        assertFalse(mJwtService.isQueryToken("garbage.token.value"));
    }

    @Test
    void isAccessToken_returnsFalseOnExpiredToken()
    {
        String expiredAccessToken = Jwts.builder()
                .subject("admin")
                .claim("type", "access")
                .issuedAt(new Date(System.currentTimeMillis() - 5_000L))
                .expiration(new Date(System.currentTimeMillis() - 1_000L))
                .issuer("sdrtrunk")
                .signWith(Keys.hmacShaKeyFor(mKeyBytes))
                .compact();

        assertFalse(mJwtService.isAccessToken(expiredAccessToken));
    }
}
