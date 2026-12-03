package com.example.library.imports;

public class InvalidCatalogRowException extends RuntimeException {

    private final int lineNumber;

    public InvalidCatalogRowException(int lineNumber, String reason) {
        super(reason);
        this.lineNumber = lineNumber;
    }

    public int getLineNumber() {
        return lineNumber;
    }
}
