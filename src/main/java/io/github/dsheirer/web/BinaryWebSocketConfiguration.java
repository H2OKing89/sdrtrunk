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

import io.github.dsheirer.web.bridge.WebSpectralService;
import org.springframework.beans.factory.annotation.Value;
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
    @Value("${web.cors.allowed-origins:http://localhost:5173,http://127.0.0.1:5173}")
    private String mCorsAllowedOrigins;

    private final WebSpectralService mWebSpectralService;

    public BinaryWebSocketConfiguration(WebSpectralService webSpectralService)
    {
        mWebSpectralService = webSpectralService;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry)
    {
        String[] origins = java.util.Arrays.stream(mCorsAllowedOrigins.split(","))
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .toArray(String[]::new);

        if(origins.length == 0)
        {
            // Empty origin list — log a warning and fall through; Spring will reject all CORS
            // requests rather than silently allowing everything.
            org.slf4j.LoggerFactory.getLogger(BinaryWebSocketConfiguration.class)
                    .warn("BinaryWebSocketConfiguration: no CORS allowed-origins configured — spectrum WebSocket CORS requests will be denied.");
        }

        registry.addHandler(mWebSpectralService, "/ws/spectrum")
                .setAllowedOrigins(origins);
    }
}
