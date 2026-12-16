package com.banking.exception;

public class BenchmarkEvidenceUnavailableException extends RuntimeException {

    public BenchmarkEvidenceUnavailableException() {
        super("Verified benchmark evidence is currently unavailable");
    }

    public BenchmarkEvidenceUnavailableException(Throwable cause) {
        super("Verified benchmark evidence is currently unavailable", cause);
    }
}
