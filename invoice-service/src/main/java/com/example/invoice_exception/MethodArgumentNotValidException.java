package com.example.invoice_exception;

public class MethodArgumentNotValidException extends RuntimeException{

	public MethodArgumentNotValidException(String message) {
		super(message);
	}
}
