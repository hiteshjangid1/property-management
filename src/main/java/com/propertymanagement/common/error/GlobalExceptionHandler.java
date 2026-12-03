package com.propertymanagement.common.error;

import com.propertymanagement.common.web.RequestInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.NoHandlerFoundException;

import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

	@ExceptionHandler(BulkValidationException.class)
	public ResponseEntity<ProblemDetail> handleBulk(BulkValidationException ex) {
		ProblemDetail detail = problem(ex.getStatus(), ex.getCode(), ex.getMessage());
		detail.setProperty("rows", ex.getRows());
		return ResponseEntity.status(ex.getStatus()).body(detail);
	}

	@ExceptionHandler(ApiException.class)
	public ResponseEntity<ProblemDetail> handleApi(ApiException ex) {
		return ResponseEntity.status(ex.getStatus())
				.body(problem(ex.getStatus(), ex.getCode(), ex.getMessage()));
	}

	@ExceptionHandler(MethodArgumentNotValidException.class)
	public ResponseEntity<ProblemDetail> handleValidation(MethodArgumentNotValidException ex) {
		Map<String, String> errors = new LinkedHashMap<>();
		for (FieldError error : ex.getBindingResult().getFieldErrors()) {
			errors.putIfAbsent(error.getField(), error.getDefaultMessage());
		}
		ProblemDetail detail = problem(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Request validation failed");
		detail.setProperty("errors", errors);
		return ResponseEntity.badRequest().body(detail);
	}

	@ExceptionHandler({HttpMessageNotReadableException.class})
	public ResponseEntity<ProblemDetail> handleUnreadable(Exception ex) {
		return ResponseEntity.badRequest()
				.body(problem(HttpStatus.BAD_REQUEST, "MALFORMED_REQUEST", "Malformed or missing request body"));
	}

	@ExceptionHandler(AccessDeniedException.class)
	public ResponseEntity<ProblemDetail> handleDenied(AccessDeniedException ex) {
		return ResponseEntity.status(HttpStatus.FORBIDDEN)
				.body(problem(HttpStatus.FORBIDDEN, "FORBIDDEN", "You do not have permission to perform this action"));
	}

	@ExceptionHandler(DataIntegrityViolationException.class)
	public ResponseEntity<ProblemDetail> handleConflict(DataIntegrityViolationException ex) {
		log.warn("Data integrity violation: {}", ex.getMostSpecificCause().getMessage());
		return ResponseEntity.status(HttpStatus.CONFLICT)
				.body(problem(HttpStatus.CONFLICT, "CONFLICT", "The request conflicts with existing data"));
	}

	@ExceptionHandler(NoHandlerFoundException.class)
	public ResponseEntity<ProblemDetail> handleNotFound(NoHandlerFoundException ex) {
		return ResponseEntity.status(HttpStatus.NOT_FOUND)
				.body(problem(HttpStatus.NOT_FOUND, "NOT_FOUND", "Resource not found"));
	}

	@ExceptionHandler(Exception.class)
	public ResponseEntity<ProblemDetail> handleUnexpected(Exception ex) {
		log.error("Unhandled exception", ex);
		return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
				.body(problem(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "An unexpected error occurred"));
	}

	private ProblemDetail problem(HttpStatus status, String code, String message) {
		ProblemDetail detail = ProblemDetail.forStatusAndDetail(status, message);
		detail.setTitle(status.getReasonPhrase());
		detail.setProperty("code", code);
		detail.setProperty("requestId", RequestInfo.requestId());
		return detail;
	}
}
