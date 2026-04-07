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

package io.github.dsheirer.web.dto;

import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.core.converter.ResolvedSchema;
import io.swagger.v3.oas.models.media.Schema;
import java.lang.reflect.Modifier;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PreferenceUpdateRequestTest
{
    @Test
    void swaggerSchema_isResolvableForTopLevelRequestType()
    {
        ResolvedSchema resolvedSchema = ModelConverters.getInstance()
                .readAllAsResolvedSchema(PreferenceUpdateRequest.class);

        assertNotNull(resolvedSchema, "ResolvedSchema must not be null");
        assertNotNull(resolvedSchema.schema, "resolvedSchema.schema must not be null");
        assertTrue(Modifier.isPublic(PreferenceUpdateRequest.class.getModifiers()));
        assertNull(PreferenceUpdateRequest.class.getEnclosingClass());

        Schema<?> requestSchema = resolvedSchema.referencedSchemas.get("PreferenceUpdateRequest");
        assertNotNull(requestSchema);
        assertNotNull(requestSchema.getProperties());
        assertNotNull(requestSchema.getProperties().get("updates"));
    }
}