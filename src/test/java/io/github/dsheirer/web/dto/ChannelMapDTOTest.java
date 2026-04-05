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
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChannelMapDTOTest
{
    @Test
    void constructor_defensivelyCopiesRanges()
    {
        ChannelMapDTO.RangeDTO original = new ChannelMapDTO.RangeDTO(1, 4, 851_012_500L, 12_500L);
        List<ChannelMapDTO.RangeDTO> source = new ArrayList<>();
        source.add(original);

        ChannelMapDTO dto = new ChannelMapDTO("map-1", "Metro", source);
        source.clear();

        assertEquals(1, dto.getRanges().size());
        assertEquals(1, dto.getRanges().get(0).getFirst());
    }

    @Test
    void getRanges_returnsUnmodifiableList()
    {
        ChannelMapDTO dto = new ChannelMapDTO("map-1", "Metro",
                List.of(new ChannelMapDTO.RangeDTO(1, 4, 851_012_500L, 12_500L)));

        assertThrows(UnsupportedOperationException.class,
                () -> dto.getRanges().add(new ChannelMapDTO.RangeDTO()));
    }

    @Test
    void setRanges_defensivelyCopies()
    {
        ChannelMapDTO dto = new ChannelMapDTO("map-1", "Metro", List.of());

        ChannelMapDTO.RangeDTO replacement = new ChannelMapDTO.RangeDTO(10, 12, 852_000_000L, 6_250L);
        List<ChannelMapDTO.RangeDTO> updated = new ArrayList<>();
        updated.add(replacement);

        dto.setRanges(updated);
        updated.clear();

        assertEquals(1, dto.getRanges().size());
        assertEquals(10, dto.getRanges().get(0).getFirst());
    }

    @Test
    void setRanges_normalizesNullToEmptyImmutable()
    {
        ChannelMapDTO dto = new ChannelMapDTO("map-1", "Metro",
                List.of(new ChannelMapDTO.RangeDTO(1, 4, 851_012_500L, 12_500L)));

        dto.setRanges(null);

        assertTrue(dto.getRanges().isEmpty());
        assertThrows(UnsupportedOperationException.class,
                () -> dto.getRanges().add(new ChannelMapDTO.RangeDTO()));
    }

    @Test
    void rangeValidation_rejectsFirstAndLastBelowMinimum()
    {
        try(ValidatorFactory validatorFactory = Validation.buildDefaultValidatorFactory())
        {
            Validator validator = validatorFactory.getValidator();
            ChannelMapDTO.RangeDTO range = new ChannelMapDTO.RangeDTO(0, 0, 851_000_000L, 12_500L);

            Set<ConstraintViolation<ChannelMapDTO.RangeDTO>> violations = validator.validate(range);

            assertFalse(violations.isEmpty());
            assertTrue(violations.stream().anyMatch(v -> "first".equals(v.getPropertyPath().toString())));
            assertTrue(violations.stream().anyMatch(v -> "last".equals(v.getPropertyPath().toString())));
        }
    }

    @Test
    void rangeValidation_rejectsNegativeBaseFrequency()
    {
        try(ValidatorFactory validatorFactory = Validation.buildDefaultValidatorFactory())
        {
            Validator validator = validatorFactory.getValidator();
            ChannelMapDTO.RangeDTO range = new ChannelMapDTO.RangeDTO(1, 2, -1L, 12_500L);

            Set<ConstraintViolation<ChannelMapDTO.RangeDTO>> violations = validator.validate(range);

            assertFalse(violations.isEmpty());
            assertTrue(violations.stream()
                    .anyMatch(v -> "baseFrequencyHz".equals(v.getPropertyPath().toString())));
        }
    }

    @Test
    void rangeValidation_rejectsNonPositiveStepSize()
    {
        try(ValidatorFactory validatorFactory = Validation.buildDefaultValidatorFactory())
        {
            Validator validator = validatorFactory.getValidator();
            ChannelMapDTO.RangeDTO range = new ChannelMapDTO.RangeDTO(1, 2, 851_000_000L, 0L);

            Set<ConstraintViolation<ChannelMapDTO.RangeDTO>> violations = validator.validate(range);

            assertFalse(violations.isEmpty());
            assertTrue(violations.stream().anyMatch(v -> "stepSizeHz".equals(v.getPropertyPath().toString())));
        }
    }

    @Test
    void rangeValidation_rejectsInvalidChannelOrder()
    {
        try(ValidatorFactory validatorFactory = Validation.buildDefaultValidatorFactory())
        {
            Validator validator = validatorFactory.getValidator();
            ChannelMapDTO.RangeDTO range = new ChannelMapDTO.RangeDTO(5, 4, 851_000_000L, 12_500L);

            Set<ConstraintViolation<ChannelMapDTO.RangeDTO>> violations = validator.validate(range);

            assertFalse(violations.isEmpty());
            assertTrue(violations.stream()
                    .anyMatch(v -> "channelOrderValid".equals(v.getPropertyPath().toString())));
        }
    }

    @Test
    void rangeValidation_rejectsFirstEqualsLast()
    {
        try(ValidatorFactory validatorFactory = Validation.buildDefaultValidatorFactory())
        {
            Validator validator = validatorFactory.getValidator();
            ChannelMapDTO.RangeDTO range = new ChannelMapDTO.RangeDTO(3, 3, 851_000_000L, 12_500L);

            Set<ConstraintViolation<ChannelMapDTO.RangeDTO>> violations = validator.validate(range);

            assertFalse(violations.isEmpty());
            assertTrue(violations.stream()
                    .anyMatch(v -> "channelOrderValid".equals(v.getPropertyPath().toString())));
        }
    }
}