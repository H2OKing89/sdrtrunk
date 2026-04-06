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

import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.NoSuchElementException;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.lang.NonNull;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * Maps exceptions to {@link ProblemDetail} (RFC 9457) responses so that the generated TypeScript
 * client receives fully-typed error shapes.
 */
@RestControllerAdvice
public class GlobalExceptionHandler
{
    private static final Logger mLog = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    private static final String REDACTED = "[REDACTED]";

    @ExceptionHandler(BadRequestException.class)
    public ProblemDetail handleRequestBadRequest(BadRequestException ex)
    {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        pd.setType(errorType("urn:sdrtrunk:error:bad-request"));
        return pd;
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ProblemDetail handleNotFound(NoSuchElementException ex)
    {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
        pd.setType(errorType("urn:sdrtrunk:error:not-found"));
        return pd;
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ProblemDetail handleNoResource(NoResourceFoundException ex)
    {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
        pd.setType(errorType("urn:sdrtrunk:error:not-found"));
        return pd;
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail handleInvalidArgument(IllegalArgumentException ex)
    {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage());
        pd.setType(errorType("urn:sdrtrunk:error:invalid-argument"));
        return pd;
    }

    @ExceptionHandler(InternalServerException.class)
    public ProblemDetail handleInternalServerException(InternalServerException ex)
    {
        mLog.error("Handled internal server exception in REST handler", ex);
        String detail = ex.getMessage() != null && !ex.getMessage().isBlank()
                ? ex.getMessage()
                : "An internal error occurred";
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, detail);
        pd.setType(errorType("urn:sdrtrunk:error:internal"));
        return pd;
    }

    @ExceptionHandler(FxThreadTimeoutException.class)
    public ProblemDetail handleFxThreadTimeout(FxThreadTimeoutException ex)
    {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage());
        pd.setType(errorType("urn:sdrtrunk:error:fx-timeout"));
        return pd;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(MethodArgumentNotValidException ex)
    {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_ENTITY, "Validation failed");
        pd.setType(errorType("urn:sdrtrunk:error:validation"));

        List<Object> errors = new ArrayList<>();
        for(FieldError fieldError : ex.getBindingResult().getFieldErrors())
        {
            LinkedHashMap<String, Object> detail = new LinkedHashMap<>();
            detail.put("field", fieldError.getField());
            detail.put("message", fieldError.getDefaultMessage());
            detail.put("rejectedValue", sanitizeRejectedValue(fieldError.getField(), fieldError.getRejectedValue()));
            errors.add(detail);
        }
        pd.setProperty("errors", errors);
        return pd;
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ProblemDetail handleTypeMismatch(MethodArgumentTypeMismatchException ex)
    {
        Class<?> requiredType = ex.getRequiredType();
        Object safeValue = sanitizeRejectedValue(ex.getName(), ex.getValue());
        String detail = "Invalid value '" + safeValue + "' for parameter '" + ex.getName() + "'";

        if("id".equals(ex.getName()) && (requiredType == Integer.class || requiredType == Integer.TYPE))
        {
            detail += ". Expected an integer id.";
        }
        else if(requiredType != null)
        {
            detail += " (expected " + requiredType.getSimpleName() + ")";
        }

        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, detail);
        pd.setType(errorType("urn:sdrtrunk:error:type-mismatch"));
        pd.setProperty("parameter", ex.getName());
        pd.setProperty("value", safeValue);
        return pd;
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ProblemDetail handleUnreadableBody(HttpMessageNotReadableException ex)
    {
        String detail = ex.getMessage() != null && ex.getMessage().contains("Required request body is missing")
                ? "Request body is required"
                : "Malformed request body";
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, detail);
        pd.setType(errorType("urn:sdrtrunk:error:request-body"));
        return pd;
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ProblemDetail handleAccessDenied(AccessDeniedException ex)
    {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, "Access denied");
        pd.setType(errorType("urn:sdrtrunk:error:forbidden"));
        return pd;
    }

    @ExceptionHandler(AuthenticationException.class)
    public ProblemDetail handleAuthentication(AuthenticationException ex)
    {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, "Authentication required");
        pd.setType(errorType("urn:sdrtrunk:error:unauthorized"));
        return pd;
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleGeneric(Exception ex)
    {
        // Defensive rethrow: @ExceptionHandler methods for AccessDeniedException and
        // AuthenticationException are registered above and will normally intercept those
        // exceptions before this handler runs.  These instanceof checks guard against the
        // rare case where a non-@ExceptionHandler path (e.g. a proxy or AOP advice) wraps
        // a security exception inside a generic Exception and routes here instead.  By
        // rethrowing we ensure Spring Security’s own filter chain handles them correctly.
        if(ex instanceof AccessDeniedException ade)
        {
            throw ade;
        }
        if(ex instanceof AuthenticationException ae)
        {
            throw ae;
        }
        mLog.error("Unhandled exception in REST handler", ex);
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR,
                "An internal error occurred");
        pd.setType(errorType("urn:sdrtrunk:error:internal"));
        return pd;
    }

    private static Object sanitizeRejectedValue(String fieldName, Object rejectedValue)
    {
        if(fieldName == null)
        {
            return rejectedValue;
        }

        String normalized = fieldName.toLowerCase(Locale.ROOT);
        if(normalized.contains("password")
                || normalized.contains("secret")
                || normalized.contains("token")
                || normalized.contains("credential")
                || normalized.contains("authorization")
                || normalized.contains("email")
                || containsSensitiveKeyFieldName(normalized)
                || normalized.contains("pin")
                || normalized.contains("ssn")
                || normalized.contains("social"))
        {
            return REDACTED;
        }

        return rejectedValue;
    }

    private static boolean containsSensitiveKeyFieldName(String normalized)
    {
        return normalized.contains("apikey")
                || normalized.contains("api_key")
                || normalized.contains("authtoken")
                || normalized.contains("authkey")
                || normalized.contains("authheader")
                || normalized.contains("secretkey")
                || normalized.contains("secret_key")
                || normalized.contains("privatekey")
                || normalized.contains("private_key");
    }

    private static @NonNull URI errorType(String value)
    {
        return Objects.requireNonNull(URI.create(value));
    }
}
