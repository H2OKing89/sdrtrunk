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

package io.github.dsheirer.web.exception;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GlobalExceptionHandlerTest
{
    @Test
    void handleFxThreadTimeout_returns503ProblemDetail()
    {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();

        ProblemDetail detail = handler.handleFxThreadTimeout(
                new FxThreadTimeoutException("Timed out waiting for FX thread dispatch"));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE.value(), detail.getStatus());
        assertEquals("Timed out waiting for FX thread dispatch", detail.getDetail());
        assertEquals("urn:sdrtrunk:error:fx-timeout", detail.getType().toString());
    }

    @Test
    void handleValidation_redactsSensitiveRejectedValues() throws Exception
    {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();
        BeanPropertyBindingResult bindingResult = new BeanPropertyBindingResult(new Object(), "request");
        bindingResult.addError(new FieldError("request", "apiKey", "abcdef", false, null, null, "too long"));
        bindingResult.addError(new FieldError("request", "privateKey", "abcdef", false, null, null, "too long"));
        bindingResult.addError(new FieldError("request", "pin", "123456", false, null, null, "too long"));
        bindingResult.addError(new FieldError("request", "ssn", "123456789", false, null, null, "too long"));
        bindingResult.addError(new FieldError("request", "socialSecurityNumber", "123-45-6789", false, null,
                null, "too long"));
        bindingResult.addError(new FieldError("request", "authorizationHeader", "Basic abcdef", false, null,
            null, "too long"));
        bindingResult.addError(new FieldError("request", "email", "user@example.com", false, null,
            null, "too long"));
        bindingResult.addError(new FieldError("request", "key", "plain-value", false, null, null, "too long"));
        bindingResult.addError(new FieldError("request", "keyboardLayout", "us", false, null, null, "too long"));

        Method method = GlobalExceptionHandlerTest.class.getDeclaredMethod("acceptRequest", Object.class);
        MethodParameter parameter = new MethodParameter(Objects.requireNonNull(method), 0);
        MethodArgumentNotValidException exception = new MethodArgumentNotValidException(parameter, bindingResult);

        ProblemDetail detail = handler.handleValidation(exception);

        assertEquals(HttpStatusCode.valueOf(422).value(), detail.getStatus());

        Map<String, Object> properties = Objects.requireNonNull(detail.getProperties());
        Object errorsProperty = properties.get("errors");
        assertNotNull(errorsProperty);

        List<?> errors = assertInstanceOf(List.class, errorsProperty);
        assertRedacted(errors, "apiKey");
        assertRedacted(errors, "privateKey");
        assertRedacted(errors, "pin");
        assertRedacted(errors, "ssn");
        assertRedacted(errors, "socialSecurityNumber");
        assertRedacted(errors, "authorizationHeader");
        assertRedacted(errors, "email");
        assertVisible(errors, "key", "plain-value");
        assertVisible(errors, "keyboardLayout", "us");
    }

    @Test
    void handleGeneric_rethrowsWrappedAccessDeniedException()
    {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();

        AccessDeniedException exception = org.junit.jupiter.api.Assertions.assertThrows(AccessDeniedException.class,
                () -> handler.handleGeneric(new RuntimeException("wrapper",
                        new AccessDeniedException("forbidden"))));

        assertEquals("forbidden", exception.getMessage());
    }

    @Test
    void handleGeneric_rethrowsWrappedAuthenticationException()
    {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();

        BadCredentialsException exception = org.junit.jupiter.api.Assertions.assertThrows(BadCredentialsException.class,
                () -> handler.handleGeneric(new RuntimeException("wrapper",
                        new BadCredentialsException("bad credentials"))));

        assertEquals("bad credentials", exception.getMessage());
    }

    private static void assertRedacted(List<?> errors, String fieldName)
    {
        assertTrue(String.valueOf(findRejectedValue(errors, fieldName)).contains("REDACTED"),
                () -> "Expected rejected value to be redacted for field: " + fieldName);
    }

    private static Object findRejectedValue(List<?> errors, String fieldName)
    {
        for(Object error : errors)
        {
            Map<?, ?> details = assertInstanceOf(Map.class, error);
            if(fieldName.equals(details.get("field")))
            {
                return details.get("rejectedValue");
            }
        }

        throw new AssertionError("Missing field in errors payload: " + fieldName);
    }

    private static void assertVisible(List<?> errors, String fieldName, Object expectedValue)
    {
        Object rejectedValue = findRejectedValue(errors, fieldName);
        assertEquals(expectedValue, rejectedValue);
        assertFalse(String.valueOf(rejectedValue).contains("REDACTED"),
                () -> "Expected rejected value to remain visible for field: " + fieldName);
    }

    @SuppressWarnings("unused")
    private static void acceptRequest(Object request)
    {
    }
}