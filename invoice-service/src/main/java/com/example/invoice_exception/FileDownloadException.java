package com.example.invoice_exception;

public class FileDownloadException extends RuntimeException {

    public FileDownloadException(String message, Throwable cause) {
        super(message, cause);
    }
}
