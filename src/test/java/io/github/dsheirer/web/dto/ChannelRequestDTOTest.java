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

class ChannelRequestDTOTest
{
    private static ValidatorFactory sValidatorFactory;
    private static Validator sValidator;

    @BeforeAll
    static void setUpValidation()
    {
        sValidatorFactory = Validation.buildDefaultValidatorFactory();
        sValidator = sValidatorFactory.getValidator();
    }

    @AfterAll
    static void tearDownValidation()
    {
        if(sValidatorFactory != null)
        {
            sValidatorFactory.close();
        }
    }

    @Test
    void frequencyHz_requiresPositiveValue()
    {
        ChannelRequestDTO dto = new ChannelRequestDTO();
        dto.setName("Test Channel");
        dto.setFrequencyHz(0L);

        Set<ConstraintViolation<ChannelRequestDTO>> violations = sValidator.validate(dto);

        assertFalse(violations.isEmpty());
        assertTrue(violations.stream().anyMatch(violation ->
                "frequencyHz".equals(violation.getPropertyPath().toString()) &&
                        "frequencyHz must be > 0 when specified".equals(violation.getMessage())));
    }

    @Test
    void frequencyHz_rejectsNegativeValue()
    {
        ChannelRequestDTO dto = new ChannelRequestDTO();
        dto.setName("Test Channel");
        dto.setFrequencyHz(-1L);

        Set<ConstraintViolation<ChannelRequestDTO>> violations = sValidator.validate(dto);

        assertFalse(violations.isEmpty());
        assertTrue(violations.stream().anyMatch(violation ->
                "frequencyHz".equals(violation.getPropertyPath().toString()) &&
                        "frequencyHz must be > 0 when specified".equals(violation.getMessage())));
    }

    @Test
    void frequencyHz_acceptsPositiveValue()
    {
        ChannelRequestDTO dto = new ChannelRequestDTO();
        dto.setName("Test Channel");
        dto.setDecoderType("P25_PHASE1");
        dto.setFrequencyHz(100L);

        Set<ConstraintViolation<ChannelRequestDTO>> violations = sValidator.validate(dto);

        assertTrue(violations.isEmpty());
    }

    @Test
    void frequencyHz_acceptsNullValue()
    {
        ChannelRequestDTO dto = new ChannelRequestDTO();
        dto.setName("Test Channel");
        dto.setDecoderType("P25_PHASE1");
        dto.setFrequencyHz(null);

        Set<ConstraintViolation<ChannelRequestDTO>> violations = sValidator.validate(dto);

        assertTrue(violations.isEmpty());
    }
}