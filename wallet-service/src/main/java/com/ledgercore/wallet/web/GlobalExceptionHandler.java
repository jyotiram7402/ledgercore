package com.ledgercore.wallet.web;

import com.ledgercore.common.error.ApiError;
import com.ledgercore.common.error.ErrorCode;
import com.ledgercore.common.money.CurrencyMismatchException;
import com.ledgercore.wallet.service.DuplicateWalletException;
import com.ledgercore.wallet.service.ForbiddenException;
import com.ledgercore.wallet.service.IdempotencyConflictException;
import com.ledgercore.wallet.service.InsufficientFundsException;
import com.ledgercore.wallet.service.ReversalNotAllowedException;
import com.ledgercore.wallet.service.TransactionNotFoundException;
import com.ledgercore.wallet.service.WalletNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.List;
import java.util.UUID;

/**
 * Translates exceptions into consistent {@link ApiError} responses with correct
 * HTTP status codes. Every response carries a traceId that is also logged, so a
 * client-reported error can be correlated with server logs.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    private static final String TRACE_HEADER = "X-Trace-Id";

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException ex,
                                                     HttpServletRequest request) {
        List<ApiError.FieldViolation> violations = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> new ApiError.FieldViolation(fe.getField(), fe.getDefaultMessage()))
                .toList();
        String traceId = traceId(request);
        log.warn("Validation failed [{}]: {}", traceId, violations);
        return build(HttpStatus.BAD_REQUEST, ApiError.of(
                ErrorCode.VALIDATION_FAILED, "Request validation failed",
                traceId, request.getRequestURI(), violations));
    }

    @ExceptionHandler(WalletNotFoundException.class)
    public ResponseEntity<ApiError> handleNotFound(WalletNotFoundException ex,
                                                   HttpServletRequest request) {
        return simple(HttpStatus.NOT_FOUND, ErrorCode.WALLET_NOT_FOUND, ex.getMessage(), request);
    }

    @ExceptionHandler(DuplicateWalletException.class)
    public ResponseEntity<ApiError> handleDuplicate(DuplicateWalletException ex,
                                                    HttpServletRequest request) {
        return simple(HttpStatus.CONFLICT, ErrorCode.DUPLICATE_WALLET, ex.getMessage(), request);
    }

    @ExceptionHandler(CurrencyMismatchException.class)
    public ResponseEntity<ApiError> handleCurrencyMismatch(CurrencyMismatchException ex,
                                                           HttpServletRequest request) {
        return simple(HttpStatus.UNPROCESSABLE_ENTITY, ErrorCode.CURRENCY_MISMATCH, ex.getMessage(), request);
    }

    @ExceptionHandler(InsufficientFundsException.class)
    public ResponseEntity<ApiError> handleInsufficientFunds(InsufficientFundsException ex,
                                                            HttpServletRequest request) {
        return simple(HttpStatus.UNPROCESSABLE_ENTITY, ErrorCode.INSUFFICIENT_FUNDS, ex.getMessage(), request);
    }

    @ExceptionHandler(IdempotencyConflictException.class)
    public ResponseEntity<ApiError> handleIdempotencyConflict(IdempotencyConflictException ex,
                                                              HttpServletRequest request) {
        return simple(HttpStatus.CONFLICT, ErrorCode.IDEMPOTENCY_CONFLICT, ex.getMessage(), request);
    }

    @ExceptionHandler(ForbiddenException.class)
    public ResponseEntity<ApiError> handleForbidden(ForbiddenException ex,
                                                    HttpServletRequest request) {
        return simple(HttpStatus.FORBIDDEN, ErrorCode.FORBIDDEN, ex.getMessage(), request);
    }

    @ExceptionHandler(TransactionNotFoundException.class)
    public ResponseEntity<ApiError> handleTransactionNotFound(TransactionNotFoundException ex,
                                                              HttpServletRequest request) {
        return simple(HttpStatus.NOT_FOUND, ErrorCode.TRANSACTION_NOT_FOUND, ex.getMessage(), request);
    }

    @ExceptionHandler(ReversalNotAllowedException.class)
    public ResponseEntity<ApiError> handleReversalNotAllowed(ReversalNotAllowedException ex,
                                                             HttpServletRequest request) {
        return simple(HttpStatus.CONFLICT, ErrorCode.REVERSAL_NOT_ALLOWED, ex.getMessage(), request);
    }

    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    public ResponseEntity<ApiError> handleOptimisticLock(ObjectOptimisticLockingFailureException ex,
                                                         HttpServletRequest request) {
        return simple(HttpStatus.CONFLICT, ErrorCode.CONCURRENT_MODIFICATION,
                "The resource was modified concurrently; please retry", request);
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    public ResponseEntity<ApiError> handleMissingHeader(MissingRequestHeaderException ex,
                                                        HttpServletRequest request) {
        return simple(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED,
                "Missing required header: " + ex.getHeaderName(), request);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiError> handleConstraintViolation(ConstraintViolationException ex,
                                                              HttpServletRequest request) {
        return simple(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED, ex.getMessage(), request);
    }

    @ExceptionHandler({IllegalArgumentException.class, ArithmeticException.class})
    public ResponseEntity<ApiError> handleBadInput(RuntimeException ex,
                                                   HttpServletRequest request) {
        return simple(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED, ex.getMessage(), request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleUnexpected(Exception ex, HttpServletRequest request) {
        String traceId = traceId(request);
        log.error("Unexpected error [{}]", traceId, ex);
        return build(HttpStatus.INTERNAL_SERVER_ERROR, ApiError.of(
                ErrorCode.INTERNAL_ERROR, "An unexpected error occurred",
                traceId, request.getRequestURI()));
    }

    private ResponseEntity<ApiError> simple(HttpStatus status, ErrorCode code, String message,
                                            HttpServletRequest request) {
        String traceId = traceId(request);
        log.warn("{} [{}]: {}", code, traceId, message);
        return build(status, ApiError.of(code, message, traceId, request.getRequestURI()));
    }

    private ResponseEntity<ApiError> build(HttpStatus status, ApiError body) {
        return ResponseEntity.status(status).body(body);
    }

    private String traceId(HttpServletRequest request) {
        String header = request.getHeader(TRACE_HEADER);
        return (header != null && !header.isBlank()) ? header : UUID.randomUUID().toString();
    }
}
