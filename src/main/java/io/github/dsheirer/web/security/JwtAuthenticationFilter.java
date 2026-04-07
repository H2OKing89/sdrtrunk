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

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Date;
import java.util.Collections;
import java.util.Objects;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Extracts and validates the {@code Authorization: Bearer <token>} header on each request.
 *
 * <p>If a valid access token is found the filter populates the {@link SecurityContextHolder}
 * so that downstream Spring Security authorisation rules see the authenticated user.
 *
 * <p>Requests to {@code /api/v1/auth/**} are skipped so the login and refresh endpoints
 * themselves remain publicly accessible.
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter
{
    private static final Logger mLog = LoggerFactory.getLogger(JwtAuthenticationFilter.class);
    private static final String BEARER_PREFIX = "Bearer ";
    private static final String QUERY_TOKEN_TYPE = "query";
    private static final String TYPE_CLAIM = "type";
    private static final long QUERY_TOKEN_MAX_REMAINING_MS = JwtService.QUERY_TOKEN_EXPIRY_MS;
    private static final String VALIDATED_QUERY_CLAIMS_ATTRIBUTE =
            JwtAuthenticationFilter.class.getName() + ".validatedQueryClaims";

    private final JwtService mJwtService;

    public JwtAuthenticationFilter(JwtService jwtService)
    {
        mJwtService = Objects.requireNonNull(jwtService, "jwtService must not be null");
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request)
    {
        // Auth endpoints are always public — no token required.
        String path = request.getServletPath();
        return path.startsWith("/api/v1/auth/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain)
            throws ServletException, IOException
    {
        String token = extractToken(request);

        if(token != null)
        {
            try
            {
                Claims claims = (Claims)request.getAttribute(VALIDATED_QUERY_CLAIMS_ATTRIBUTE);
                if(claims == null)
                {
                    claims = mJwtService.validateToken(token);
                }
                String username = claims.getSubject();

                if(username != null && SecurityContextHolder.getContext().getAuthentication() == null)
                {
                    // Verify it is an access token, or a query token on an audio streaming endpoint.
                    boolean isAccess = mJwtService.isAccessToken(claims);
                    boolean isQueryOnAudioPath = !isAccess
                            && mJwtService.isQueryToken(claims)
                            && isAudioStreamPath(request);

                    if(isAccess || isQueryOnAudioPath)
                    {
                        UsernamePasswordAuthenticationToken auth =
                                new UsernamePasswordAuthenticationToken(
                                        username,
                                        null,
                                        Collections.singletonList(new SimpleGrantedAuthority("ROLE_ADMIN")));
                        SecurityContextHolder.getContext().setAuthentication(auth);
                    }
                    else
                    {
                        mLog.debug("Rejected non-access token on API endpoint {}", request.getServletPath());
                    }
                }
            }
            catch(JwtException e)
            {
                // Invalid / expired token — let Spring Security's access-denied handler respond.
                mLog.debug("JWT validation failed for {}: {}", request.getServletPath(), e.getMessage());
            }
        }

        filterChain.doFilter(request, response);
    }

    /**
     * Extracts the JWT from:
     * <ol>
     *   <li>{@code Authorization: Bearer <token>} header (preferred)</li>
     *   <li>{@code ?token=<token>} query parameter (fallback for {@code <audio src>} which
     *       cannot send custom request headers)</li>
     * </ol>
     */
    private String extractToken(HttpServletRequest request)
    {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if(header != null && header.startsWith(BEARER_PREFIX))
        {
            return header.substring(BEARER_PREFIX.length()).trim();
        }

        // Query-string tokens can leak via browser history, intermediary logs, and Referer headers.
        // Restricting this fallback to audio streaming plus short-lived query tokens reduces risk.
        // See WEB_SECURITY_NOTES.md#jwt-query-token-fallback for trade-offs and preferred alternatives.
        if(isAudioStreamPath(request))
        {
            String queryToken = request.getParameter("token");
            if(queryToken != null && !queryToken.isBlank())
            {
                String trimmed = queryToken.trim();
                Optional<Claims> validatedClaims = isAllowedShortLivedQueryToken(trimmed);
                if(validatedClaims.isPresent())
                {
                    request.setAttribute(VALIDATED_QUERY_CLAIMS_ATTRIBUTE, validatedClaims.get());
                    return trimmed;
                }

                mLog.debug("Rejected query token for audio endpoint {}", request.getServletPath());
            }
        }

        return null;
    }

    private boolean isAudioStreamPath(HttpServletRequest request)
    {
        String path = request.getServletPath();
        return path != null && path.startsWith("/api/v1/audio/stream/");
    }

    private Optional<Claims> isAllowedShortLivedQueryToken(String token)
    {
        try
        {
            Claims claims = mJwtService.validateToken(token);
            String tokenType = claims.get(TYPE_CLAIM, String.class);
            if(!QUERY_TOKEN_TYPE.equals(tokenType))
            {
                return Optional.empty();
            }

            Date expiration = claims.getExpiration();
            if(expiration == null)
            {
                return Optional.empty();
            }

            long remainingMs = expiration.getTime() - System.currentTimeMillis();
            return remainingMs > 0 && remainingMs <= QUERY_TOKEN_MAX_REMAINING_MS
                    ? Optional.of(claims)
                    : Optional.empty();
        }
        catch(JwtException e)
        {
            return Optional.empty();
        }
    }
}
