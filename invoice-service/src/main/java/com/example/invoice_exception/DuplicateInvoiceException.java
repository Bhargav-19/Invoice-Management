package com.example.invoice_exception;

public class DuplicateInvoiceException extends RuntimeException{

	public DuplicateInvoiceException(String message) {
        super(message);
    }
}
