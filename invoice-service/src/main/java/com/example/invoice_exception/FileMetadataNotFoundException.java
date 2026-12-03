package com.example.invoice_exception;

public class FileMetadataNotFoundException extends RuntimeException {

    public FileMetadataNotFoundException(String message) {
        super(message);
    }
}
