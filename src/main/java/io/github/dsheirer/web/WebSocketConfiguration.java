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
import java.util.Objects;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Bean;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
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
    private static final long STOMP_HEARTBEAT_MS = 10_000L;

    private final UserPreferences mUserPreferences;
    private final ObjectProvider<ThreadPoolTaskScheduler> mStompHeartbeatSchedulerProvider;

    public WebSocketConfiguration(UserPreferences userPreferences,
                                  @Qualifier("stompHeartbeatScheduler")
                                  ObjectProvider<ThreadPoolTaskScheduler> stompHeartbeatSchedulerProvider)
    {
        mUserPreferences = Objects.requireNonNull(userPreferences, "userPreferences must not be null");
        mStompHeartbeatSchedulerProvider = Objects.requireNonNull(stompHeartbeatSchedulerProvider,
                "stompHeartbeatSchedulerProvider must not be null");
    }

    @Bean
    public ThreadPoolTaskScheduler stompHeartbeatScheduler()
    {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(2);
        scheduler.setThreadNamePrefix("stomp-heartbeat-");
        scheduler.setWaitForTasksToCompleteOnShutdown(true);
        scheduler.setAwaitTerminationSeconds(5);
        return scheduler;
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry)
    {
        String[] allowedOrigins = CorsOriginParser.parseAllowedOrigins(
            mUserPreferences.getWebServerPreference().getCorsAllowedOrigins());

        var endpoint = registry.addEndpoint("/ws/stomp");
        if(allowedOrigins.length > 0)
        {
            endpoint.setAllowedOriginPatterns(allowedOrigins);
        }
        else
        {
            throw new IllegalStateException(
                    "WebSocketConfiguration: web.cors.allowed-origins resolved to no usable values for /ws/stomp;"
                    + " set the web.cors.allowed-origins property before starting the web server");
        }

        endpoint.withSockJS()
            .setHeartbeatTime(STOMP_HEARTBEAT_MS)
            .setTaskScheduler(mStompHeartbeatSchedulerProvider.getObject());
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry)
    {
        // In-memory STOMP broker — all topics live under /topic.
        //
        // Single-node restriction: the simple broker holds all topic subscriptions in the local
        // JVM.  Messages published on one node are not visible to subscribers on another node.
        // This is appropriate for the sdrtrunk embedded deployment model (one process per SDR
        // appliance).  If you need horizontal scaling, message durability, or cross-node fan-out,
        // migrate to an external broker relay, for example:
        //
        //   registry.enableStompBrokerRelay("/topic")
        //           .setRelayHost("localhost")
        //           .setRelayPort(61613)          // RabbitMQ STOMP plugin or ActiveMQ default
        //           .setClientLogin("guest")
        //           .setClientPasscode("guest");
        //
        // Recommended brokers: RabbitMQ (with rabbitmq_stomp plugin) or Apache ActiveMQ.
        // See WEB_PLATFORM_PLAN.md §Deployment for guidance on when to make this migration.
        registry.enableSimpleBroker("/topic")
            .setHeartbeatValue(new long[]{STOMP_HEARTBEAT_MS, STOMP_HEARTBEAT_MS})
            .setTaskScheduler(mStompHeartbeatSchedulerProvider.getObject());
        // Application-destination prefix for client-to-server @MessageMapping methods
        registry.setApplicationDestinationPrefixes("/app");
    }
}
