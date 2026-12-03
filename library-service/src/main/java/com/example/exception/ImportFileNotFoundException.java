package com.example.library.exception;

public class ImportFileNotFoundException extends RuntimeException {
    public ImportFileNotFoundException(String message) {
        super(message);
    }
}
