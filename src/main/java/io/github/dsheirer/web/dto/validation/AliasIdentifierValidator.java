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

package io.github.dsheirer.web.dto.validation;

import io.github.dsheirer.web.dto.AliasIdentifierDTO;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Validates discriminator-specific required fields on {@link AliasIdentifierDTO}.
 */
public class AliasIdentifierValidator implements ConstraintValidator<ValidAliasIdentifier, AliasIdentifierDTO>
{
    @Override
    public boolean isValid(AliasIdentifierDTO dto, ConstraintValidatorContext context)
    {
        if(dto == null)
        {
            return true;
        }

        String type = trimToNull(dto.getType());
        if(type == null)
        {
            return true;
        }

        String normalizedType = type.toUpperCase(Locale.ROOT);
        List<String> missingFields = new ArrayList<>();

        switch(normalizedType)
        {
            case "TALKGROUP", "RADIO_ID" -> {
                requireString(dto.getProtocol(), "protocol", missingFields);
                requireInteger(dto.getValue(), "value", missingFields);
            }
            case "TALKGROUP_RANGE", "RADIO_ID_RANGE" -> {
                requireString(dto.getProtocol(), "protocol", missingFields);
                requireInteger(dto.getMinValue(), "minValue", missingFields);
                requireInteger(dto.getMaxValue(), "maxValue", missingFields);
            }
            case "P25_FULLY_QUALIFIED_TALKGROUP", "P25_FULLY_QUALIFIED_RADIO_ID" -> {
                requireString(dto.getProtocol(), "protocol", missingFields);
                requireInteger(dto.getWacn(), "wacn", missingFields);
                requireInteger(dto.getSystem(), "system", missingFields);
                requireInteger(dto.getValue(), "value", missingFields);
            }
            case "ESN" -> requireString(dto.getEsn(), "esn", missingFields);
            case "BROADCAST_CHANNEL" -> requireString(dto.getChannelName(), "channelName", missingFields);
            case "STATUS", "UNIT_STATUS" -> requireInteger(dto.getStatus(), "status", missingFields);
            case "PRIORITY" -> requireInteger(dto.getPriority(), "priority", missingFields);
            case "LOJACK" -> {
                requireString(dto.getLoJackId(), "loJackId", missingFields);
                requireString(dto.getLoJackFunction(), "loJackFunction", missingFields);
            }
            case "DCS" -> requireString(dto.getDcsCode(), "dcsCode", missingFields);
            default -> {
                // Forward-compatibility: accept unknown identifier types without validation so that
                // a newer server can send identifier types that an older validator does not know about.
                return true;
            }
        }

        if(!missingFields.isEmpty())
        {
            return buildViolation(context,
                    "type " + normalizedType + " requires field(s): " + String.join(", ", missingFields));
        }

        if(("TALKGROUP_RANGE".equals(normalizedType) || "RADIO_ID_RANGE".equals(normalizedType))
                && dto.getMinValue() != null
                && dto.getMaxValue() != null
                && dto.getMinValue() > dto.getMaxValue())
        {
            return buildViolation(context, "type " + normalizedType + " requires minValue <= maxValue");
        }

        return true;
    }

    private static boolean buildViolation(ConstraintValidatorContext context, String message)
    {
        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(message)
                .addPropertyNode("type")
                .addConstraintViolation();
        return false;
    }

    private static void requireString(String value, String fieldName, List<String> missingFields)
    {
        if(trimToNull(value) == null)
        {
            missingFields.add(fieldName);
        }
    }

    private static void requireInteger(Integer value, String fieldName, List<String> missingFields)
    {
        if(value == null)
        {
            missingFields.add(fieldName);
        }
    }

    private static String trimToNull(String value)
    {
        if(value == null)
        {
            return null;
        }

        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
