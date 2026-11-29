package com.ebike.common.exception;

import java.time.OffsetDateTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;

/** Answers the REST API (the @RestController classes) in JSON. The HTML pages have their own advice, WebExceptionHandler. */
@RestControllerAdvice(annotations = RestController.class)
public class ApiExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ApiErrorResponse> handleResponseStatusException(ResponseStatusException exception) {
        HttpStatus status = HttpStatus.valueOf(exception.getStatusCode().value());
        String message = exception.getReason() == null || exception.getReason().isBlank()
            ? status.getReasonPhrase()
            : exception.getReason();

        return ResponseEntity.status(status)
            .body(new ApiErrorResponse(
                status.value(),
                status.getReasonPhrase(),
                message,
                OffsetDateTime.now().toString()
            ));
    }

    /** A body that is not valid JSON, or a field of the wrong type (a word where a number belongs). */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiErrorResponse> handleUnreadableBody(HttpMessageNotReadableException exception) {
        return badRequest("Dữ liệu gửi lên không hợp lệ.");
    }

    /** A query or path value of the wrong type, such as ?page=abc. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiErrorResponse> handleBadArgument(MethodArgumentTypeMismatchException exception) {
        return badRequest("Giá trị của tham số \"" + exception.getName() + "\" không hợp lệ.");
    }

    /** A required query parameter that is missing, such as a quote without ?amount=. */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiErrorResponse> handleMissingParameter(MissingServletRequestParameterException exception) {
        return badRequest("Thiếu tham số \"" + exception.getParameterName() + "\".");
    }

    /** A row lock that could not be had, or a deadlock the database broke: nothing was saved, so the person can simply try again. */
    @ExceptionHandler(PessimisticLockingFailureException.class)
    public ResponseEntity<ApiErrorResponse> handleLockFailure(PessimisticLockingFailureException exception) {
        HttpStatus status = HttpStatus.CONFLICT;
        return ResponseEntity.status(status).body(new ApiErrorResponse(status.value(), status.getReasonPhrase(),
            "Dữ liệu đang được người khác xử lý cùng lúc. Vui lòng tải lại và thử lại.",
            OffsetDateTime.now().toString()));
    }

    /**
     * Safety net: a value the database refused (too long, a missing required column). Services validate first, and the duplicate-key
     * cases they expect are turned into 409 where they happen, so what reaches here is a bad input, never a server fault.
     * The SQL and constraint names stay in the log, not in the answer.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiErrorResponse> handleDataIntegrity(DataIntegrityViolationException exception) {
        LOG.warn("Database refused a value: {}", exception.getMostSpecificCause().getMessage());
        return badRequest("Dữ liệu không hợp lệ hoặc quá dài.");
    }

    /**
     * MariaDB reports "Data too long for column" through a driver exception that Spring files under another DataAccessException type,
     * so it is recognised by the SQL state (22001) or the vendor code (1406) down the cause chain. Anything else keeps its old handling
     * (the exception is passed on, so a real SQL fault is still a server error).
     */
    @ExceptionHandler(org.springframework.dao.DataAccessException.class)
    public ResponseEntity<ApiErrorResponse> handleDataAccess(org.springframework.dao.DataAccessException exception) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause() == cause ? null : cause.getCause()) {
            if (cause instanceof java.sql.SQLException sql && ("22001".equals(sql.getSQLState()) || sql.getErrorCode() == 1406)) {
                LOG.warn("Database refused a value that is too long: {}", sql.getMessage());
                return badRequest("Dữ liệu không hợp lệ hoặc quá dài.");
            }
        }
        throw exception;
    }

    private static ResponseEntity<ApiErrorResponse> badRequest(String message) {
        HttpStatus status = HttpStatus.BAD_REQUEST;
        return ResponseEntity.status(status)
            .body(new ApiErrorResponse(status.value(), status.getReasonPhrase(), message, OffsetDateTime.now().toString()));
    }

    public record ApiErrorResponse(
        int status,
        String error,
        String message,
        String timestamp
    ) {
    }
}
