package io.github.pati97084.ledger.common;

/**
 * The request is well-formed but not allowed, e.g. debiting a frozen account. Mapped to HTTP 422.
 */
public class BusinessRuleException extends RuntimeException {

    public BusinessRuleException(String message) {
        super(message);
    }
}
