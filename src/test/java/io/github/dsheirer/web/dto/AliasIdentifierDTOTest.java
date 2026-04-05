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
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AliasIdentifierDTOTest
{
    @Test
    void talkgroup_requiresProtocolAndValue()
    {
        try(ValidatorFactory validatorFactory = Validation.buildDefaultValidatorFactory())
        {
            Validator validator = validatorFactory.getValidator();
            AliasIdentifierDTO dto = new AliasIdentifierDTO();
            dto.setType("TALKGROUP");

            Set<ConstraintViolation<AliasIdentifierDTO>> violations = validator.validate(dto);

            assertFalse(violations.isEmpty());
            assertTrue(violations.stream().anyMatch(violation ->
                    violation.getMessage().contains("requires field(s): protocol, value")));
        }
    }

    @Test
    void esn_requiresEsnField()
    {
        try(ValidatorFactory validatorFactory = Validation.buildDefaultValidatorFactory())
        {
            Validator validator = validatorFactory.getValidator();
            AliasIdentifierDTO dto = new AliasIdentifierDTO();
            dto.setType("ESN");

            Set<ConstraintViolation<AliasIdentifierDTO>> violations = validator.validate(dto);

            assertFalse(violations.isEmpty());
            assertTrue(violations.stream().anyMatch(violation ->
                    violation.getMessage().contains("requires field(s): esn")));
        }
    }

    @Test
    void talkgroupRange_requiresOrderedBounds()
    {
        try(ValidatorFactory validatorFactory = Validation.buildDefaultValidatorFactory())
        {
            Validator validator = validatorFactory.getValidator();
            AliasIdentifierDTO dto = new AliasIdentifierDTO();
            dto.setType("TALKGROUP_RANGE");
            dto.setProtocol("APCO25");
            dto.setMinValue(200);
            dto.setMaxValue(100);

            Set<ConstraintViolation<AliasIdentifierDTO>> violations = validator.validate(dto);

            assertFalse(violations.isEmpty());
            assertTrue(violations.stream().anyMatch(violation ->
                    violation.getMessage().contains("requires minValue <= maxValue")));
        }
    }

    @Test
    void validTalkgroup_hasNoViolations()
    {
        try(ValidatorFactory validatorFactory = Validation.buildDefaultValidatorFactory())
        {
            Validator validator = validatorFactory.getValidator();
            AliasIdentifierDTO dto = new AliasIdentifierDTO();
            dto.setType("TALKGROUP");
            dto.setProtocol("APCO25");
            dto.setValue(1234);

            Set<ConstraintViolation<AliasIdentifierDTO>> violations = validator.validate(dto);

            assertTrue(violations.isEmpty());
        }
    }
}
