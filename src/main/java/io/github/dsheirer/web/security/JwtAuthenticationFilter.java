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

import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Collections;
import java.util.Objects;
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
                String username = mJwtService.extractUsername(token);

                if(username != null && SecurityContextHolder.getContext().getAuthentication() == null)
                {
                    // Verify it is an access token (not a refresh token used on an API endpoint).
                    if(mJwtService.isAccessToken(token))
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

        String queryToken = request.getParameter("token");
        if(queryToken != null && !queryToken.isBlank())
        {
            return queryToken.trim();
        }

        return null;
    }
}
