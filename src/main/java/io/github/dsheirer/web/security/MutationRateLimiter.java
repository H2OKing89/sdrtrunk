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

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import io.github.dsheirer.preference.UserPreferences;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Lightweight per-client token-bucket limiter for REST mutation endpoints.
 */
public class MutationRateLimiter
{
    private static final Logger LOGGER = LoggerFactory.getLogger(MutationRateLimiter.class);
    private static final long BUCKET_EXPIRE_AFTER_ACCESS_MINUTES = 30L;
    private static final long BUCKET_MAX_SIZE = 10_000L;

    /** Accepts bare IPv4, IPv6, and IPv6-scoped addresses up to 45 characters. */
    private static final Pattern IP_PATTERN = Pattern.compile("^[0-9a-fA-F.:]{1,45}(%\\w+)?$");

    private final UserPreferences mUserPreferences;
    private final Cache<String, TokenBucket> mBuckets = CacheBuilder.newBuilder()
            .expireAfterAccess(BUCKET_EXPIRE_AFTER_ACCESS_MINUTES, TimeUnit.MINUTES)
            .maximumSize(BUCKET_MAX_SIZE)
            .build();

    public MutationRateLimiter(UserPreferences userPreferences)
    {
        mUserPreferences = Objects.requireNonNull(userPreferences, "userPreferences must not be null");
    }

    public boolean tryAcquire(HttpServletRequest request)
    {
        return tryAcquire(resolveClientKey(request));
    }

    boolean tryAcquire(String clientKey)
    {
        int tokensPerSecond = mUserPreferences.getWebServerPreference().getMutationRateLimitRps();
        String normalizedClientKey = (clientKey == null || clientKey.isBlank()) ? "unknown" : clientKey;

        try
        {
            // tokensPerSecond doubles as both the refill rate and the burst capacity
            return mBuckets.get(normalizedClientKey, TokenBucket::new).tryAcquire(tokensPerSecond);
        }
        catch(ExecutionException e)
        {
            throw new IllegalStateException("Unable to create mutation rate limit bucket for client: " +
                    normalizedClientKey, e);
        }
    }

    private String resolveClientKey(HttpServletRequest request)
    {
        if(request == null)
        {
            return "unknown";
        }

        if(mUserPreferences.getWebServerPreference().isTrustXForwardedFor())
        {
            String forwardedFor = request.getHeader("X-Forwarded-For");
            if(forwardedFor != null && !forwardedFor.isBlank())
            {
                int comma = forwardedFor.indexOf(',');
                String candidate = (comma >= 0 ? forwardedFor.substring(0, comma) : forwardedFor).trim();
                if(IP_PATTERN.matcher(candidate).matches())
                {
                    return candidate;
                }
                logUnknownBucketFallback(request, "trusted proxy mode enabled but X-Forwarded-For header invalid");
                return request.getRemoteAddr() != null ? request.getRemoteAddr() : "unknown";
            }

            logUnknownBucketFallback(request, "trusted proxy mode enabled but X-Forwarded-For header missing");
            return request.getRemoteAddr() != null ? request.getRemoteAddr() : "unknown";
        }

        String remoteAddr = request.getRemoteAddr();

        if(remoteAddr == null || remoteAddr.isBlank())
        {
            logUnknownBucketFallback(request, "remote address missing");
            return "unknown";
        }

        return remoteAddr;
    }

    private void logUnknownBucketFallback(HttpServletRequest request, String reason)
    {
        LOGGER.warn("MutationRateLimiter: using shared 'unknown' client bucket ({}) method={} uri={}",
                reason, request.getMethod(), request.getRequestURI());
    }

    private static class TokenBucket
    {
        private double mTokens;
        private long mLastRefillNanos;
        private boolean mInitialized;

        synchronized boolean tryAcquire(int capacity)
        {
            long now = System.nanoTime();
            if(!mInitialized)
            {
                mTokens = capacity;
                mLastRefillNanos = now;
                mInitialized = true;
            }
            else
            {
                double elapsedSeconds = (now - mLastRefillNanos) / 1_000_000_000.0;
                mTokens = Math.min(capacity, mTokens + (elapsedSeconds * capacity));
                mLastRefillNanos = now;
            }

            if(mTokens < 1.0)
            {
                return false;
            }

            mTokens -= 1.0;
            return true;
        }
    }
}