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

package io.github.dsheirer.web;

import io.github.dsheirer.preference.UserPreferences;
import io.github.dsheirer.web.bridge.WebSpectralService;
import java.util.Objects;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

/**
 * Registers raw binary WebSocket handlers (non-STOMP).
 *
 * <p>The spectrum handler is registered at {@code /ws/spectrum}.  Clients pass the tuner
 * identifier as a query parameter: {@code /ws/spectrum?tunerId=<id>}.
 *
 * <p>STOMP/SockJS is handled separately in {@link WebSocketConfiguration}.
 */
@Configuration
@EnableWebSocket
public class BinaryWebSocketConfiguration implements WebSocketConfigurer
{
    private final WebSpectralService mWebSpectralService;
    private final UserPreferences mUserPreferences;

    public BinaryWebSocketConfiguration(WebSpectralService webSpectralService,
                                        UserPreferences userPreferences)
    {
        mWebSpectralService = Objects.requireNonNull(webSpectralService, "webSpectralService must not be null");
        mUserPreferences = Objects.requireNonNull(userPreferences, "userPreferences must not be null");
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry)
    {
        String rawOrigins = mUserPreferences.getWebServerPreference().getCorsAllowedOrigins();
        String[] origins = CorsOriginParser.parseAllowedOrigins(rawOrigins);

        if(origins.length == 0)
        {
            throw new IllegalStateException(
                    "BinaryWebSocketConfiguration: web.server.cors.allowed.origins='" + rawOrigins
                    + "' produced no usable values for /ws/spectrum; update the saved web server preference");
        }

        registry.addHandler(mWebSpectralService, "/ws/spectrum")
        .setAllowedOriginPatterns(origins);
    }
}
