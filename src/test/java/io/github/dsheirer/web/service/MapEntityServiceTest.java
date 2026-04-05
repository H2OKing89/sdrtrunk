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
 * *****************************************************************************
 */

package io.github.dsheirer.web.service;

import io.github.dsheirer.identifier.Identifier;
import io.github.dsheirer.identifier.IdentifierCollection;
import io.github.dsheirer.identifier.configuration.AliasListConfigurationIdentifier;
import io.github.dsheirer.map.PlottableEntityHistory;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MapEntityServiceTest
{
    @Test
    void createEntityId_encodesAliasListAndIdentifierComponents()
    {
        PlottableEntityHistory entityHistory = mock(PlottableEntityHistory.class);
        IdentifierCollection identifierCollection = mock(IdentifierCollection.class);
        Identifier<?> identifier = mock(Identifier.class);

        when(entityHistory.getIdentifierCollection()).thenReturn(identifierCollection);
        when(identifierCollection.getAliasListConfiguration())
                .thenReturn(AliasListConfigurationIdentifier.create("list|name"));
        doReturn(identifier).when(entityHistory).getIdentifier();
        when(identifier.toString()).thenReturn("radio|1");

        String expected = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("list|name".getBytes(StandardCharsets.UTF_8))
                + "." +
                Base64.getUrlEncoder().withoutPadding()
                        .encodeToString("radio|1".getBytes(StandardCharsets.UTF_8));

        assertEquals(expected, MapEntityService.createEntityId(entityHistory));
    }

    @Test
    void createEntityId_defaultsAliasListWhenAliasListConfigurationMissing()
    {
        PlottableEntityHistory entityHistory = mock(PlottableEntityHistory.class);
        IdentifierCollection identifierCollection = mock(IdentifierCollection.class);
        Identifier<?> identifier = mock(Identifier.class);

        when(entityHistory.getIdentifierCollection()).thenReturn(identifierCollection);
        when(identifierCollection.getAliasListConfiguration()).thenReturn(null);
        doReturn(identifier).when(entityHistory).getIdentifier();
        when(identifier.toString()).thenReturn("radio-42");

        String expected = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("(no alias list)".getBytes(StandardCharsets.UTF_8))
                + "." +
                Base64.getUrlEncoder().withoutPadding()
                        .encodeToString("radio-42".getBytes(StandardCharsets.UTF_8));

        assertEquals(expected, MapEntityService.createEntityId(entityHistory));
    }

    @Test
    void createEntityId_encodesLiteralNullWhenIdentifierMissing()
    {
        PlottableEntityHistory entityHistory = mock(PlottableEntityHistory.class);
        IdentifierCollection identifierCollection = mock(IdentifierCollection.class);

        when(entityHistory.getIdentifierCollection()).thenReturn(identifierCollection);
        when(identifierCollection.getAliasListConfiguration())
                .thenReturn(AliasListConfigurationIdentifier.create("ops"));
        doReturn(null).when(entityHistory).getIdentifier();

        String expected = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("ops".getBytes(StandardCharsets.UTF_8))
                + "." +
                Base64.getUrlEncoder().withoutPadding()
                        .encodeToString("null".getBytes(StandardCharsets.UTF_8));

        assertEquals(expected, MapEntityService.createEntityId(entityHistory));
    }

    @Test
    void createEntityId_encodesUtf8AliasListAndIdentifierComponents()
    {
        PlottableEntityHistory entityHistory = mock(PlottableEntityHistory.class);
        IdentifierCollection identifierCollection = mock(IdentifierCollection.class);
        Identifier<?> identifier = mock(Identifier.class);

        String aliasListName = "联络-🚒";
        String identifierValue = "радио-شبكة-📻";

        when(entityHistory.getIdentifierCollection()).thenReturn(identifierCollection);
        when(identifierCollection.getAliasListConfiguration())
                .thenReturn(AliasListConfigurationIdentifier.create(aliasListName));
        doReturn(identifier).when(entityHistory).getIdentifier();
        when(identifier.toString()).thenReturn(identifierValue);

        String expected = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(aliasListName.getBytes(StandardCharsets.UTF_8))
                + "." +
                Base64.getUrlEncoder().withoutPadding()
                        .encodeToString(identifierValue.getBytes(StandardCharsets.UTF_8));

        assertEquals(expected, MapEntityService.createEntityId(entityHistory));
    }
}