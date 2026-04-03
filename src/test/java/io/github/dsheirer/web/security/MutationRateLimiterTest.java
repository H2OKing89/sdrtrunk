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
import io.github.dsheirer.preference.UserPreferences;
import io.github.dsheirer.preference.web.WebServerPreference;
import java.lang.reflect.Field;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MutationRateLimiterTest
{
    @Test
    void bucketStore_usesEvictingCache() throws Exception
    {
        Field field = MutationRateLimiter.class.getDeclaredField("mBuckets");
        assertTrue(Cache.class.isAssignableFrom(field.getType()));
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
        assertTrue(limiter.tryAcquire("unknown"));
    }
}