package io.github.pati97084.ledger.common;

/**
 * The request conflicts with the current state, e.g. reversing an entry twice. Mapped to HTTP 409.
 */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
