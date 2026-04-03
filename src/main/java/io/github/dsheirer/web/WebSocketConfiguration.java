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

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

/**
 * Configures STOMP over SockJS at {@code /ws/stomp}.
 *
 * Raw binary WebSocket handlers for audio and spectrum are registered separately in
 * {@link WebServerManager} via a plain {@code WebSocketHandler} registration.
 */
@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfiguration implements WebSocketMessageBrokerConfigurer
{
    @Value("${web.cors.allowed-origins:http://localhost:5173,http://127.0.0.1:5173}")
    private String mCorsAllowedOrigins;

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry)
    {
        registry.addEndpoint("/ws/stomp")
                .setAllowedOriginPatterns(
                        java.util.Arrays.stream(mCorsAllowedOrigins.split(","))
                                .map(String::trim)
                                .filter(s -> !s.isBlank())
                                .toArray(String[]::new))
                .withSockJS();
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry)
    {
        // In-memory broker — all topics live under /topic.
        // This deployment assumes a single application instance; STOMP messages are not shared
        // across nodes unless the server is migrated to an external broker relay.
        registry.enableSimpleBroker("/topic");
        // Application-destination prefix for client-to-server @MessageMapping methods
        registry.setApplicationDestinationPrefixes("/app");
    }
}
