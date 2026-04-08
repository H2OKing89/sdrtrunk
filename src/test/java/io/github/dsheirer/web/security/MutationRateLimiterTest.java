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
import io.github.dsheirer.preference.web.WebServerPreference;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MutationRateLimiterTest
{
    private static final int BUCKET_CAPACITY_OVERFLOW_COUNT = 10_100;

    @Test
    void bucketStore_allowsNewBucketsWhenCapacityExceeded()
    {
        UserPreferences userPreferences = mock(UserPreferences.class);
        WebServerPreference webServerPreference = mock(WebServerPreference.class);
        when(userPreferences.getWebServerPreference()).thenReturn(webServerPreference);
        when(webServerPreference.getMutationRateLimitRps()).thenReturn(1);

        MutationRateLimiter limiter = new MutationRateLimiter(userPreferences);

        assertTrue(limiter.tryAcquire("client-0"));

        for(int index = 1; index <= BUCKET_CAPACITY_OVERFLOW_COUNT; index++)
        {
            assertTrue(limiter.tryAcquire("client-" + index));
        }

        // Poll until the token bucket refills (max 5 s) instead of a fixed sleep.
        long deadline = System.nanoTime() + 5_000_000_000L;
        boolean refilled = false;
        while(System.nanoTime() < deadline)
        {
            if(limiter.tryAcquire("client-0"))
            {
                refilled = true;
                break;
            }
            try
            {
                Thread.sleep(50L);
            }
            catch(InterruptedException e)
            {
                Thread.currentThread().interrupt();
                throw new AssertionError("Interrupted while waiting for token bucket refill", e);
            }
        }
        assertTrue(refilled, "Expected client-0 token bucket to refill within 5 seconds");
    }

    @Test
    void tryAcquire_enforcesRateLimitForSingleBucket()
    {
        UserPreferences userPreferences = mock(UserPreferences.class);
        WebServerPreference webServerPreference = mock(WebServerPreference.class);
        when(userPreferences.getWebServerPreference()).thenReturn(webServerPreference);
        when(webServerPreference.getMutationRateLimitRps()).thenReturn(2);

        MutationRateLimiter limiter = new MutationRateLimiter(userPreferences);

        assertTrue(limiter.tryAcquire("client"));
        assertTrue(limiter.tryAcquire("client"));
        assertFalse(limiter.tryAcquire("client"));
    }

    @Test
    void tryAcquire_nullClientKeyFallsBackToUnknownBucket()
    {
        UserPreferences userPreferences = mock(UserPreferences.class);
        WebServerPreference webServerPreference = mock(WebServerPreference.class);
        when(userPreferences.getWebServerPreference()).thenReturn(webServerPreference);
        when(webServerPreference.getMutationRateLimitRps()).thenReturn(2);

        MutationRateLimiter limiter = new MutationRateLimiter(userPreferences);

        assertTrue(limiter.tryAcquire((String)null));
        assertTrue(limiter.tryAcquire((String)null));
        assertFalse(limiter.tryAcquire((String)null));
    }
}