package com.example.invoice_exception;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.bind.MethodArgumentNotValidException;

import jakarta.servlet.http.HttpServletRequest;

@RestControllerAdvice
public class GlobalExceptionHandler {

	
	
	
	 @ExceptionHandler(DuplicateInvoiceException.class)
	    public ResponseEntity<ApiErrorResponse> handleDuplicate(
	            DuplicateInvoiceException ex,
	            HttpServletRequest request) {

	        return buildResponse(
	                HttpStatus.CONFLICT,
	                ex.getMessage(),
	                request.getRequestURI(),
	                null
	        );
	    }

	 @ExceptionHandler(InvoiceNotFoundException.class)
	 public ResponseEntity<ApiErrorResponse> handleInvoiceNotFound(
	         InvoiceNotFoundException ex,
	         HttpServletRequest request) {

	     return buildResponse(
	             HttpStatus.NOT_FOUND,
	             ex.getMessage(),
	             request.getRequestURI(),
	             null
	     );
	 }
	 
	 
	 @ExceptionHandler(MethodArgumentNotValidException.class)
	 public ResponseEntity<ApiErrorResponse> handleValidationException(
	         MethodArgumentNotValidException ex,
	         HttpServletRequest request) {

	     Map<String, String> errors = new HashMap<>();

	     ex.getBindingResult().getFieldErrors().forEach(error -> {
	         errors.put(
	                 error.getField(),
	                 error.getDefaultMessage()
	         );
	     });

	     ApiErrorResponse response = new ApiErrorResponse(
	             LocalDateTime.now(),
	             HttpStatus.BAD_REQUEST.value(),
	             "Bad Request",
	             "Validation failed",
	             request.getRequestURI(),
	             errors
	     );

	     return ResponseEntity
	             .status(HttpStatus.BAD_REQUEST)
	             .body(response);
	 }
	 
	 private ResponseEntity<ApiErrorResponse> buildResponse(
	            HttpStatus status,
	            String message,
	            String path,
	            Map<String, String> validationErrors) {

	        ApiErrorResponse response = new ApiErrorResponse(
	                LocalDateTime.now(),
	                status.value(),
	                status.getReasonPhrase(),
	                message,
	                path,
	                validationErrors
	        );

	        return ResponseEntity.status(status).body(response);
	    }
}
