package com.example.library.exception;

public class RemoteCircuitOpenException extends RuntimeException {
    public RemoteCircuitOpenException(String message, Throwable cause) {
        super(message, cause);
    }
}
