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

class ChannelRequestDTOTest
{
    @Test
    void frequencyHz_requiresPositiveValue()
    {
        try(ValidatorFactory validatorFactory = Validation.buildDefaultValidatorFactory())
        {
            Validator validator = validatorFactory.getValidator();
            ChannelRequestDTO dto = new ChannelRequestDTO();
            dto.setName("Test Channel");
            dto.setFrequencyHz(0L);

            Set<ConstraintViolation<ChannelRequestDTO>> violations = validator.validate(dto);

            assertFalse(violations.isEmpty());
            assertTrue(violations.stream().anyMatch(violation ->
                    "frequencyHz".equals(violation.getPropertyPath().toString()) &&
                            "frequencyHz must be > 0 when specified".equals(violation.getMessage())));
        }
    }

    @Test
    void frequencyHz_rejectsNegativeValue()
    {
        try(ValidatorFactory validatorFactory = Validation.buildDefaultValidatorFactory())
        {
            Validator validator = validatorFactory.getValidator();
            ChannelRequestDTO dto = new ChannelRequestDTO();
            dto.setName("Test Channel");
            dto.setFrequencyHz(-1L);

            Set<ConstraintViolation<ChannelRequestDTO>> violations = validator.validate(dto);

            assertFalse(violations.isEmpty());
            assertTrue(violations.stream().anyMatch(violation ->
                    "frequencyHz".equals(violation.getPropertyPath().toString()) &&
                            "frequencyHz must be > 0 when specified".equals(violation.getMessage())));
        }
    }

    @Test
    void frequencyHz_acceptsPositiveValue()
    {
        try(ValidatorFactory validatorFactory = Validation.buildDefaultValidatorFactory())
        {
            Validator validator = validatorFactory.getValidator();
            ChannelRequestDTO dto = new ChannelRequestDTO();
            dto.setName("Test Channel");
            dto.setFrequencyHz(100L);

            Set<ConstraintViolation<ChannelRequestDTO>> violations = validator.validate(dto);

            assertTrue(violations.isEmpty());
        }
    }

    @Test
    void frequencyHz_acceptsNullValue()
    {
        try(ValidatorFactory validatorFactory = Validation.buildDefaultValidatorFactory())
        {
            Validator validator = validatorFactory.getValidator();
            ChannelRequestDTO dto = new ChannelRequestDTO();
            dto.setName("Test Channel");
            dto.setFrequencyHz(null);

            Set<ConstraintViolation<ChannelRequestDTO>> violations = validator.validate(dto);

            assertTrue(violations.isEmpty());
        }
    }
}