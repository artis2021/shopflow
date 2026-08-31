package com.shopflow.common.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;
import java.util.stream.Collectors;

/**
 * Translates domain and validation exceptions into RFC 7807 {@link ProblemDetail}
 * responses so every error shares one machine-readable shape.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final String BASE_TYPE = "https://shopflow.example/problems/";

    @ExceptionHandler(ResourceNotFoundException.class)
    public ProblemDetail handleNotFound(ResourceNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, "Resource not found", ex.getMessage(), "not-found");
    }

    @ExceptionHandler(InsufficientStockException.class)
    public ProblemDetail handleInsufficientStock(InsufficientStockException ex) {
        return problem(HttpStatus.CONFLICT, "Insufficient stock", ex.getMessage(), "insufficient-stock");
    }

    @ExceptionHandler(IllegalOrderStateTransitionException.class)
    public ProblemDetail handleIllegalTransition(IllegalOrderStateTransitionException ex) {
        return problem(HttpStatus.CONFLICT, "Illegal order state transition", ex.getMessage(),
                "illegal-state-transition");
    }

    @ExceptionHandler(PaymentAmountMismatchException.class)
    public ProblemDetail handleAmountMismatch(PaymentAmountMismatchException ex) {
        return problem(HttpStatus.UNPROCESSABLE_ENTITY, "Payment amount mismatch", ex.getMessage(),
                "payment-amount-mismatch");
    }

    /** Bean Validation failures on request bodies. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(MethodArgumentNotValidException ex) {
        String detail = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> fe.getField() + ": " + fe.getDefaultMessage())
                .collect(Collectors.joining("; "));
        return problem(HttpStatus.BAD_REQUEST, "Validation failed", detail, "validation");
    }

    private ProblemDetail problem(HttpStatus status, String title, String detail, String type) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detail);
        pd.setTitle(title);
        pd.setType(URI.create(BASE_TYPE + type));
        return pd;
    }
}
