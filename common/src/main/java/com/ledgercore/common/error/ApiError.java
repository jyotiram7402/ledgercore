package com.ledgercore.common.error;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.List;

/**
 * Consistent error payload returned by every service's global exception handler.
 *
 * @param code    stable machine-readable {@link ErrorCode}
 * @param message human-readable summary (safe to display / log)
 * @param traceId correlation id, echoed so a client can quote it in support requests
 * @param path    request path that produced the error
 * @param details optional field-level validation details
 * @param timestamp server time the error was produced
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiError(
        ErrorCode code,
        String message,
        String traceId,
        String path,
        List<FieldViolation> details,
        Instant timestamp
) {
    public static ApiError of(ErrorCode code, String message, String traceId, String path) {
        return new ApiError(code, message, traceId, path, null, Instant.now());
    }

    public static ApiError of(ErrorCode code, String message, String traceId, String path,
                              List<FieldViolation> details) {
        return new ApiError(code, message, traceId, path, details, Instant.now());
    }

    /** A single field-level validation problem. */
    public record FieldViolation(String field, String message) {
    }
}
