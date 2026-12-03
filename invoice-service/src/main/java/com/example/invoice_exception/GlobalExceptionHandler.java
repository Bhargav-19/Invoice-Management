package com.example.invoice_exception;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

import jakarta.servlet.http.HttpServletRequest;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger logger =
            LoggerFactory.getLogger(GlobalExceptionHandler.class);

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

    @ExceptionHandler(InvalidFileException.class)
    public ResponseEntity<ApiErrorResponse> handleInvalidFile(
            InvalidFileException ex,
            HttpServletRequest request) {

        return buildResponse(
                HttpStatus.BAD_REQUEST,
                ex.getMessage(),
                request.getRequestURI(),
                null
        );
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiErrorResponse> handleFileTooLarge(
            MaxUploadSizeExceededException ex,
            HttpServletRequest request) {

        return buildResponse(
                HttpStatus.PAYLOAD_TOO_LARGE,
                "The uploaded file exceeds the maximum allowed size.",
                request.getRequestURI(),
                null
        );
    }

    @ExceptionHandler({
            MissingServletRequestParameterException.class,
            MissingServletRequestPartException.class
    })
    public ResponseEntity<ApiErrorResponse> handleMissingUploadInput(
            Exception ex,
            HttpServletRequest request) {

        return buildResponse(
                HttpStatus.BAD_REQUEST,
                "username, filename, and file are required.",
                request.getRequestURI(),
                null
        );
    }

    @ExceptionHandler(FileUploadException.class)
    public ResponseEntity<ApiErrorResponse> handleFileUploadFailure(
            FileUploadException ex,
            HttpServletRequest request) {

        logger.atError()
                .addKeyValue("eventName", "file_upload_failed")
                .setCause(ex)
                .log("File upload failed");

        return buildResponse(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "The file upload could not be completed.",
                request.getRequestURI(),
                null
        );
    }

    @ExceptionHandler(FileMetadataNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleFileNotFound(
            FileMetadataNotFoundException ex,
            HttpServletRequest request) {

        return buildResponse(
                HttpStatus.NOT_FOUND,
                ex.getMessage(),
                request.getRequestURI(),
                null
        );
    }

    @ExceptionHandler(FileDownloadException.class)
    public ResponseEntity<ApiErrorResponse> handleFileDownloadFailure(
            FileDownloadException ex,
            HttpServletRequest request) {

        logger.atError()
                .addKeyValue("eventName", "file_download_failed")
                .setCause(ex)
                .log("File download failed");

        return buildResponse(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "The file download could not be completed.",
                request.getRequestURI(),
                null
        );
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
