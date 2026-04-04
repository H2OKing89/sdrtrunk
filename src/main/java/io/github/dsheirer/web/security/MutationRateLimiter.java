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

/**
 * Lightweight per-client token-bucket limiter for REST mutation endpoints.
 */
public class MutationRateLimiter
{
    private static final long BUCKET_EXPIRE_AFTER_ACCESS_MINUTES = 30L;
    private static final long BUCKET_MAX_SIZE = 10_000L;

    private final UserPreferences mUserPreferences;
    private final boolean mTrustXForwardedFor;
    private final Cache<String, TokenBucket> mBuckets = CacheBuilder.newBuilder()
            .expireAfterAccess(BUCKET_EXPIRE_AFTER_ACCESS_MINUTES, TimeUnit.MINUTES)
            .maximumSize(BUCKET_MAX_SIZE)
            .build();

    public MutationRateLimiter(UserPreferences userPreferences)
    {
        mUserPreferences = Objects.requireNonNull(userPreferences, "userPreferences must not be null");
        mTrustXForwardedFor = userPreferences.getWebServerPreference().isTrustXForwardedFor();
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

        if(mTrustXForwardedFor)
        {
            String forwardedFor = request.getHeader("X-Forwarded-For");
            if(forwardedFor != null && !forwardedFor.isBlank())
            {
                int comma = forwardedFor.indexOf(',');
                return (comma >= 0 ? forwardedFor.substring(0, comma) : forwardedFor).trim();
            }
        }

        String remoteAddr = request.getRemoteAddr();
        return (remoteAddr == null || remoteAddr.isBlank()) ? "unknown" : remoteAddr;
    }

    private static class TokenBucket
    {
        private double mTokens;
        private long mLastRefillNanos;

        synchronized boolean tryAcquire(int capacity)
        {
            long now = System.nanoTime();
            if(mLastRefillNanos == 0L)
            {
                mTokens = capacity;
                mLastRefillNanos = now;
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