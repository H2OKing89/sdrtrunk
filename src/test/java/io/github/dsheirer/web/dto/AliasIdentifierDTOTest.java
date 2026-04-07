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

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.util.Set;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AliasIdentifierDTOTest
{
    private static ValidatorFactory sValidatorFactory;
    private static Validator sValidator;

    @BeforeAll
    static void setUpValidator()
    {
        sValidatorFactory = Validation.buildDefaultValidatorFactory();
        sValidator = sValidatorFactory.getValidator();
    }

    @AfterAll
    static void tearDownValidator()
    {
        if(sValidatorFactory != null)
        {
            sValidatorFactory.close();
        }
    }

    @Test
    void talkgroup_requiresProtocolAndValue()
    {
        AliasIdentifierDTO dto = new AliasIdentifierDTO();
        dto.setType("TALKGROUP");

        Set<ConstraintViolation<AliasIdentifierDTO>> violations = sValidator.validate(dto);

        assertFalse(violations.isEmpty());
        assertTrue(violations.stream().anyMatch(violation ->
                violation.getMessage().contains("requires field(s): protocol, value")));
    }

    @Test
    void esn_requiresEsnField()
    {
        AliasIdentifierDTO dto = new AliasIdentifierDTO();
        dto.setType("ESN");

        Set<ConstraintViolation<AliasIdentifierDTO>> violations = sValidator.validate(dto);

        assertFalse(violations.isEmpty());
        assertTrue(violations.stream().anyMatch(violation ->
                violation.getMessage().contains("requires field(s): esn")));
    }

    @Test
    void talkgroupRange_requiresOrderedBounds()
    {
        AliasIdentifierDTO dto = new AliasIdentifierDTO();
        dto.setType("TALKGROUP_RANGE");
        dto.setProtocol("APCO25");
        dto.setMinValue(200);
        dto.setMaxValue(100);

        Set<ConstraintViolation<AliasIdentifierDTO>> violations = sValidator.validate(dto);

        assertFalse(violations.isEmpty());
        assertTrue(violations.stream().anyMatch(violation ->
                violation.getMessage().contains("requires minValue <= maxValue")));
    }

    @Test
    void validTalkgroup_hasNoViolations()
    {
        AliasIdentifierDTO dto = new AliasIdentifierDTO();
        dto.setType("TALKGROUP");
        dto.setProtocol("APCO25");
        dto.setValue(1234);

        Set<ConstraintViolation<AliasIdentifierDTO>> violations = sValidator.validate(dto);

        assertTrue(violations.isEmpty());
    }
}
