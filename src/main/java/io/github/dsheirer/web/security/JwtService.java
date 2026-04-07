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
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.util.Base64;
import java.util.Date;
import java.util.Objects;
import javax.crypto.SecretKey;

/**
 * Issues and validates HS256-signed JWTs for the embedded web server.
 *
 * <ul>
 *   <li>Access tokens expire after {@value #ACCESS_TOKEN_EXPIRY_MS} ms (15 minutes).</li>
 *   <li>Refresh tokens expire after {@value #REFRESH_TOKEN_EXPIRY_MS} ms (7 days).</li>
 * </ul>
 *
 * The signing secret is loaded lazily from {@link UserPreferences} on first use and cached
 * in-process.  If the stored secret changes (e.g. env-var override) a JVM restart is required.
 */
public class JwtService
{
    /** 15 minutes in milliseconds. */
    public static final long ACCESS_TOKEN_EXPIRY_MS = 15L * 60 * 1_000;

    /** 7 days in milliseconds. */
    public static final long REFRESH_TOKEN_EXPIRY_MS = 7L * 24 * 60 * 60 * 1_000;

    /** 60 seconds in milliseconds. */
    public static final long QUERY_TOKEN_EXPIRY_MS = 60_000L;

    private static final String CLAIM_TYPE = "type";
    private static final String TYPE_ACCESS = "access";
    private static final String TYPE_REFRESH = "refresh";
    private static final String TYPE_QUERY = "query";
    private static final String ISSUER = "sdrtrunk";

    private final UserPreferences mUserPreferences;
    private volatile SecretKey mSecretKey;

    public JwtService(UserPreferences userPreferences)
    {
        mUserPreferences = Objects.requireNonNull(userPreferences, "userPreferences must not be null");
    }

    /**
     * Generates a short-lived access token for the given username.
     *
     * @param username the subject to embed in the token
     * @return compact JWT string
     */
    public String generateAccessToken(String username)
    {
        Objects.requireNonNull(username, "username must not be null");
        if (username.isBlank())
        {
            throw new IllegalArgumentException("username must not be blank");
        }
        Date now = new Date();
        Date expiry = new Date(now.getTime() + ACCESS_TOKEN_EXPIRY_MS);

        return Jwts.builder()
                .subject(username)
                .claim(CLAIM_TYPE, TYPE_ACCESS)
                .issuedAt(now)
                .expiration(expiry)
                .issuer(ISSUER)
                .signWith(getSecretKey())
                .compact();
    }

    /**
     * Generates a long-lived refresh token for the given username.
     *
     * @param username the subject to embed in the token
     * @return compact JWT string
     */
    public String generateRefreshToken(String username)
    {
        Objects.requireNonNull(username, "username must not be null");
        if(username.isBlank())
        {
            throw new IllegalArgumentException("username must not be blank");
        }
        Date now = new Date();
        Date expiry = new Date(now.getTime() + REFRESH_TOKEN_EXPIRY_MS);

        return Jwts.builder()
                .subject(username)
                .claim(CLAIM_TYPE, TYPE_REFRESH)
                .issuedAt(now)
                .expiration(expiry)
                .issuer(ISSUER)
                .signWith(getSecretKey())
                .compact();
    }

    /**
     * Generates a very short-lived token intended only for audio query-string fallback.
     *
     * <p>Query tokens are used only for environments where media playback cannot send
     * Authorization headers. They are intentionally short-lived to limit exposure.
     */
    public String generateQueryToken(String username)
    {
        Objects.requireNonNull(username, "username must not be null");
        if(username.isBlank())
        {
            throw new IllegalArgumentException("username must not be blank");
        }
        Date now = new Date();
        Date expiry = new Date(now.getTime() + QUERY_TOKEN_EXPIRY_MS);

        return Jwts.builder()
                .subject(username)
                .claim(CLAIM_TYPE, TYPE_QUERY)
                .issuedAt(now)
                .expiration(expiry)
                .issuer(ISSUER)
                .signWith(getSecretKey())
                .compact();
    }

    /**
     * Validates a token and returns its claims.
     *
     * @param token compact JWT string
     * @return parsed {@link Claims}
     * @throws JwtException if the token is invalid, expired, or has a bad signature
     */
    public Claims validateToken(String token)
    {
        Objects.requireNonNull(token, "token must not be null");
        return Jwts.parser()
                .verifyWith(getSecretKey())
                .requireIssuer(ISSUER)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    /**
     * Extracts the username (subject) from a token after full validation.
     *
     * <p>This method delegates to {@link #validateToken(String)}, so signature, expiration,
     * and token structure are verified before the subject is returned.
     *
     * @param token compact JWT string
     * @return the subject claim
     * @throws JwtException if the token is invalid, expired, or has a bad signature
     */
    public String extractUsername(String token)
    {
        return validateToken(token).getSubject();
    }

    /**
     * Parses and validates the token, returning its claims.
     *
     * <p>Prefer this method over combining the boolean type-check methods with
     * {@link #extractUsername(String)} to avoid parsing the same token multiple times.
     *
     * @param token compact JWT string
     * @return parsed {@link Claims}
     * @throws JwtException if the token is invalid, expired, or has a bad signature
     */
    public Claims getClaims(String token)
    {
        return validateToken(token);
    }

    /**
     * Returns {@code true} if the token carries a {@code type=access} claim and is not expired.
     */
    public boolean isAccessToken(String token)
    {
        try
        {
            Claims claims = validateToken(token);
            return TYPE_ACCESS.equals(claims.get(CLAIM_TYPE, String.class));
        }
        catch(JwtException e)
        {
            return false;
        }
    }

    /**
     * Returns {@code true} if pre-parsed claims carry a {@code type=access} claim.
     */
    public boolean isAccessToken(Claims claims)
    {
        return TYPE_ACCESS.equals(claims.get(CLAIM_TYPE, String.class));
    }

    /**
     * Returns {@code true} if the token carries a {@code type=refresh} claim and is not expired.
     */
    public boolean isRefreshToken(String token)
    {
        try
        {
            Claims claims = validateToken(token);
            return TYPE_REFRESH.equals(claims.get(CLAIM_TYPE, String.class));
        }
        catch(JwtException e)
        {
            return false;
        }
    }

    /**
     * Returns {@code true} if pre-parsed claims carry a {@code type=refresh} claim.
     */
    public boolean isRefreshToken(Claims claims)
    {
        return TYPE_REFRESH.equals(claims.get(CLAIM_TYPE, String.class));
    }

    /**
     * Returns {@code true} if the token carries a {@code type=query} claim and is not expired.
     */
    public boolean isQueryToken(String token)
    {
        try
        {
            Claims claims = validateToken(token);
            return TYPE_QUERY.equals(claims.get(CLAIM_TYPE, String.class));
        }
        catch(JwtException e)
        {
            return false;
        }
    }

    /**
     * Returns {@code true} if pre-parsed claims carry a {@code type=query} claim.
     */
    public boolean isQueryToken(Claims claims)
    {
        return TYPE_QUERY.equals(claims.get(CLAIM_TYPE, String.class));
    }

    // ── Private helpers ───────────────────────────────────────────────────────

    private SecretKey getSecretKey()
    {
        if(mSecretKey == null)
        {
            synchronized(this)
            {
                if(mSecretKey == null)
                {
                    String b64Secret = mUserPreferences.getWebServerPreference().getJwtSecretBase64();
                    byte[] keyBytes;

                    try
                    {
                        keyBytes = Base64.getDecoder().decode(b64Secret);
                    }
                    catch(IllegalArgumentException e)
                    {
                        throw new IllegalStateException(
                                "Invalid Base64 JWT secret from WebServerPreference.getJwtSecretBase64()",
                                e);
                    }

                    if(keyBytes.length < 32)
                    {
                        throw new IllegalStateException("JWT secret key must decode to at least 32 bytes (256 bits)");
                    }

                    mSecretKey = Keys.hmacShaKeyFor(keyBytes);
                }
            }
        }
        return mSecretKey;
    }
}
