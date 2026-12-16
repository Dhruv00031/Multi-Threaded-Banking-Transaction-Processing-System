package com.banking.exception;

import com.banking.dto.ApiErrorResponse;
import com.banking.dto.DepositRequest;
import com.banking.dto.TransferRequest;
import com.banking.dto.WithdrawalRequest;
import com.banking.enums.TransactionAttemptOutcome;
import com.banking.service.TransactionAttemptRecorder;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.time.LocalDateTime;
import java.util.stream.Collectors;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    private final TransactionAttemptRecorder attemptRecorder;

    public GlobalExceptionHandler(TransactionAttemptRecorder attemptRecorder) {
        this.attemptRecorder = attemptRecorder;
    }

    @ExceptionHandler(AccountNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleAccountNotFound(
            AccountNotFoundException exception,
            HttpServletRequest request) {
        return error(HttpStatus.NOT_FOUND, exception.getMessage(), request);
    }

    @ExceptionHandler(CustomerNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleCustomerNotFound(
            CustomerNotFoundException exception,
            HttpServletRequest request) {
        return error(HttpStatus.NOT_FOUND, exception.getMessage(), request);
    }

    @ExceptionHandler(TransactionNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleTransactionNotFound(
            TransactionNotFoundException exception,
            HttpServletRequest request) {
        return error(HttpStatus.NOT_FOUND, exception.getMessage(), request);
    }

    @ExceptionHandler(DuplicateTransactionException.class)
    public ResponseEntity<ApiErrorResponse> handleDuplicateTransaction(
            DuplicateTransactionException exception,
            HttpServletRequest request) {
        return error(HttpStatus.CONFLICT, exception.getMessage(), request);
    }

    @ExceptionHandler(InsufficientBalanceException.class)
    public ResponseEntity<ApiErrorResponse> handleInsufficientBalance(
            InsufficientBalanceException exception,
            HttpServletRequest request) {
        return error(HttpStatus.CONFLICT, exception.getMessage(), request);
    }

    @ExceptionHandler(InactiveAccountException.class)
    public ResponseEntity<ApiErrorResponse> handleInactiveAccount(
            InactiveAccountException exception,
            HttpServletRequest request) {
        return error(HttpStatus.CONFLICT, exception.getMessage(), request);
    }

    @ExceptionHandler(InvalidTransactionException.class)
    public ResponseEntity<ApiErrorResponse> handleInvalidTransaction(
            InvalidTransactionException exception,
            HttpServletRequest request) {
        return error(HttpStatus.BAD_REQUEST, exception.getMessage(), request);
    }

    @ExceptionHandler(InvalidReportParameterException.class)
    public ResponseEntity<ApiErrorResponse> handleInvalidReportParameter(
            InvalidReportParameterException exception,
            HttpServletRequest request) {
        return error(HttpStatus.BAD_REQUEST, exception.getMessage(), request);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiErrorResponse> handleInvalidParameterType(
            MethodArgumentTypeMismatchException exception,
            HttpServletRequest request) {
        return error(
                HttpStatus.BAD_REQUEST,
                "Invalid value for parameter '" + exception.getName() + "'",
                request);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> handleInvalidRequest(
            MethodArgumentNotValidException exception,
            HttpServletRequest request) {
        logValidationFailure(exception, request);
        String message = exception.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .collect(Collectors.joining("; "));
        return error(HttpStatus.BAD_REQUEST, message, request);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiErrorResponse> handleConstraintViolation(
            ConstraintViolationException exception,
            HttpServletRequest request) {
        logRejectedRequest(
                request,
                "ValidationFailure",
                "unavailable",
                "unavailable",
                "unavailable",
                exception.getClass().getSimpleName(),
                "Validation constraint violated");
        return error(HttpStatus.BAD_REQUEST, exception.getMessage(), request);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiErrorResponse> handleUnreadableRequest(HttpServletRequest request) {
        logRejectedRequest(
                request,
                "MalformedRequest",
                "unavailable",
                "unavailable",
                "unavailable",
                "MalformedRequest",
                "Request body is missing or malformed");
        return error(HttpStatus.BAD_REQUEST, "Request body is missing or malformed", request);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleResourceNotFound(HttpServletRequest request) {
        return error(HttpStatus.NOT_FOUND, "The requested resource was not found", request);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiErrorResponse> handleDataConflict(HttpServletRequest request) {
        return error(HttpStatus.CONFLICT, "The request conflicts with existing data", request);
    }

    @ExceptionHandler(TransactionProcessingUnavailableException.class)
    public ResponseEntity<ApiErrorResponse> handleTransactionProcessingUnavailable(
            TransactionProcessingUnavailableException exception,
            HttpServletRequest request) {
        return error(HttpStatus.SERVICE_UNAVAILABLE, exception.getMessage(), request);
    }

    @ExceptionHandler(BenchmarkEvidenceUnavailableException.class)
    public ResponseEntity<ApiErrorResponse> handleBenchmarkEvidenceUnavailable(
            BenchmarkEvidenceUnavailableException exception,
            HttpServletRequest request) {
        return error(
                HttpStatus.SERVICE_UNAVAILABLE,
                "Verified benchmark evidence is currently unavailable",
                request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> handleUnexpectedFailure(
            Exception exception,
            HttpServletRequest request) {
        LOGGER.error("Unexpected request failure for {}", request.getRequestURI(), exception);
        return error(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "An unexpected error occurred",
                request);
    }

    private ResponseEntity<ApiErrorResponse> error(
            HttpStatus status,
            String message,
            HttpServletRequest request) {
        return ResponseEntity.status(status).body(new ApiErrorResponse(
                LocalDateTime.now(),
                status.value(),
                status.getReasonPhrase(),
                message,
                request.getRequestURI()));
    }

    private void logValidationFailure(
            MethodArgumentNotValidException exception,
            HttpServletRequest request) {
        String transactionId = "unavailable";
        String sourceAccountId = "unavailable";
        String destinationAccountId = "unavailable";
        Object target = exception.getBindingResult().getTarget();
        if (target instanceof DepositRequest deposit) {
            transactionId = deposit.transactionId();
            destinationAccountId = deposit.accountId();
        } else if (target instanceof WithdrawalRequest withdrawal) {
            transactionId = withdrawal.transactionId();
            sourceAccountId = withdrawal.accountId();
        } else if (target instanceof TransferRequest transfer) {
            transactionId = transfer.transactionId();
            sourceAccountId = transfer.sourceAccountId();
            destinationAccountId = transfer.destinationAccountId();
        }
        logRejectedRequest(
                request,
                "ValidationFailure",
                transactionId,
                sourceAccountId,
                destinationAccountId,
                "ValidationFailure",
                "Request validation failed");
    }

    private void logRejectedRequest(
            HttpServletRequest request,
            String errorCategory,
            String transactionId,
            String sourceAccountId,
            String destinationAccountId,
            String category,
            String reason) {
        String attemptId = "ATT-" + java.util.UUID.randomUUID();
        String operation = operationFor(request);
        String fields = "attemptId=" + attemptId + " transactionId=" + transactionId
                + " sourceAccountId=" + sourceAccountId
                + " destinationAccountId=" + destinationAccountId
                + " threadName=" + Thread.currentThread().getName()
                + " operation=" + operation
                + " result=REQUEST_REJECTED durationMs=0 errorCategory=" + errorCategory;
        LOGGER.warn("{}", escapeLogValue(fields));
        attemptRecorder.record(
                attemptId,
                "unavailable".equals(transactionId) ? null : transactionId,
                operation,
                "unavailable".equals(sourceAccountId) ? null : sourceAccountId,
                "unavailable".equals(destinationAccountId) ? null : destinationAccountId,
                TransactionAttemptOutcome.REQUEST_REJECTED,
                category,
                reason,
                Thread.currentThread().getName(),
                0L);
    }

    private String operationFor(HttpServletRequest request) {
        String uri = request.getRequestURI();
        if (uri != null && uri.endsWith("/deposit")) return "DEPOSIT";
        if (uri != null && uri.endsWith("/withdraw")) return "WITHDRAWAL";
        if (uri != null && uri.endsWith("/transfer")) return "TRANSFER";
        return "UNKNOWN";
    }

    private String escapeLogValue(String value) {
        return value.replace("\\", "\\\\")
                .replace("\r", "\\r")
                .replace("\n", "\\n")
                .replace("\t", "\\t");
    }
}
