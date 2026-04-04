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

import io.github.dsheirer.web.dto.AuthTokenDTO;
import io.github.dsheirer.web.security.JwtService;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.net.URI;
import java.util.Arrays;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Authentication endpoints for the JWT-based login flow.
 *
 * <ul>
 *   <li>{@code POST /api/v1/auth/token}  — Exchange username + password for an access token and
 *       refresh cookie.</li>
 *   <li>{@code POST /api/v1/auth/refresh} — Exchange the {@code refresh} cookie for a new access
 *       token.</li>
 *   <li>{@code POST /api/v1/auth/logout}  — Clear the {@code refresh} cookie.</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController
{
    /** Cookie name used to carry the refresh token. */
    static final String REFRESH_COOKIE_NAME = "refresh";

    /** Cookie path — scoped to the refresh endpoint only so it is not sent on every API call. */
    static final String REFRESH_COOKIE_PATH = "/api/v1/auth/refresh";

    private final JwtService mJwtService;
    private final AuthenticationManager mAuthenticationManager;

    public AuthController(JwtService jwtService, AuthenticationManager authenticationManager)
    {
        mJwtService = Objects.requireNonNull(jwtService, "jwtService must not be null");
        mAuthenticationManager = Objects.requireNonNull(authenticationManager,
                "authenticationManager must not be null");
    }

    /**
     * Login: validates credentials and issues a short-lived access token plus a
     * {@code httpOnly; SameSite=Strict} refresh cookie.
     */
    @PostMapping(value = "/token",
                 consumes = MediaType.APPLICATION_JSON_VALUE,
                 produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> login(@RequestBody LoginRequest request, HttpServletResponse response)
    {
        if(request == null
                || request.username() == null || request.username().isBlank()
                || request.password() == null || request.password().isBlank())
        {
            ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
                    "username and password are required");
            pd.setType(URI.create("urn:sdrtrunk:error:bad-request"));
            return ResponseEntity.badRequest().body(pd);
        }

        try
        {
            mAuthenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(request.username(), request.password()));
        }
        catch(BadCredentialsException e)
        {
            ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED,
                    "Invalid username or password");
            pd.setTitle("Unauthorized");
            pd.setType(URI.create("urn:sdrtrunk:error:unauthorized"));
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(pd);
        }

        String accessToken = mJwtService.generateAccessToken(request.username());
        String refreshToken = mJwtService.generateRefreshToken(request.username());

        addRefreshCookie(response, refreshToken);

        long expiresIn = JwtService.ACCESS_TOKEN_EXPIRY_MS / 1_000;
        return ResponseEntity.ok(new AuthTokenDTO(accessToken, expiresIn));
    }

    /**
     * Refresh: reads the {@code refresh} cookie and issues a new access token.
     */
    @PostMapping(value = "/refresh", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> refresh(HttpServletRequest request, HttpServletResponse response)
    {
        String refreshToken = getRefreshCookie(request);

        if(refreshToken == null)
        {
            ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED,
                    "No refresh token cookie present");
            pd.setTitle("Unauthorized");
            pd.setType(URI.create("urn:sdrtrunk:error:unauthorized"));
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(pd);
        }

        try
        {
            if(!mJwtService.isRefreshToken(refreshToken))
            {
                ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED,
                        "Invalid or expired refresh token");
                pd.setTitle("Unauthorized");
                pd.setType(URI.create("urn:sdrtrunk:error:unauthorized"));
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(pd);
            }

            String username = mJwtService.extractUsername(refreshToken);
            String newAccessToken = mJwtService.generateAccessToken(username);
            String newRefreshToken = mJwtService.generateRefreshToken(username);

            // Rotate the refresh token.
            addRefreshCookie(response, newRefreshToken);

            long expiresIn = JwtService.ACCESS_TOKEN_EXPIRY_MS / 1_000;
            return ResponseEntity.ok(new AuthTokenDTO(newAccessToken, expiresIn));
        }
        catch(JwtException e)
        {
            ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED,
                    "Invalid or expired refresh token");
            pd.setTitle("Unauthorized");
            pd.setType(URI.create("urn:sdrtrunk:error:unauthorized"));
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(pd);
        }
    }

    /**
     * Logout: clears the refresh cookie.
     */
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletResponse response)
    {
        Cookie expiredCookie = new Cookie(REFRESH_COOKIE_NAME, "");
        expiredCookie.setPath(REFRESH_COOKIE_PATH);
        expiredCookie.setHttpOnly(true);
        expiredCookie.setMaxAge(0);
        response.addCookie(expiredCookie);
        return ResponseEntity.noContent().build();
    }

    // ── Private helpers ───────────────────────────────────────────────────────

    private void addRefreshCookie(HttpServletResponse response, String refreshToken)
    {
        Cookie cookie = new Cookie(REFRESH_COOKIE_NAME, refreshToken);
        cookie.setPath(REFRESH_COOKIE_PATH);
        cookie.setHttpOnly(true);
        // MaxAge in seconds — align with the refresh token lifetime.
        cookie.setMaxAge((int) (JwtService.REFRESH_TOKEN_EXPIRY_MS / 1_000));
        // Note: SameSite is set via the header since Servlet API < 6 does not expose it on Cookie.
        response.addCookie(cookie);
        response.addHeader("Set-Cookie",
                REFRESH_COOKIE_NAME + "=" + refreshToken
                + "; Path=" + REFRESH_COOKIE_PATH
                + "; HttpOnly; SameSite=Strict"
                + "; Max-Age=" + (JwtService.REFRESH_TOKEN_EXPIRY_MS / 1_000));
    }

    private String getRefreshCookie(HttpServletRequest request)
    {
        Cookie[] cookies = request.getCookies();
        if(cookies == null)
        {
            return null;
        }
        return Arrays.stream(cookies)
                .filter(c -> REFRESH_COOKIE_NAME.equals(c.getName()))
                .map(Cookie::getValue)
                .findFirst()
                .orElse(null);
    }

    // ── Request body record ───────────────────────────────────────────────────

    /**
     * Login request body.
     *
     * @param username the admin username
     * @param password the plaintext password (transmitted only over localhost / TLS)
     */
    public record LoginRequest(String username, String password)
    {
    }
}
