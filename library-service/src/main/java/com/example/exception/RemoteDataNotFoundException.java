package com.example.library.exception;

public class RemoteDataNotFoundException extends RuntimeException {
    public RemoteDataNotFoundException(String message) {
        super(message);
    }
}
