package io.github.pati97084.ledger.common;

import java.math.BigDecimal;

/**
 * A debit would take an account's available balance below zero.
 */
public class InsufficientFundsException extends BusinessRuleException {

    private final String accountNumber;
    private final BigDecimal available;
    private final BigDecimal requested;

    public InsufficientFundsException(String accountNumber, BigDecimal available, BigDecimal requested) {
        super("Account " + accountNumber + " has " + available.toPlainString() + " available, "
                + requested.toPlainString() + " requested");
        this.accountNumber = accountNumber;
        this.available = available;
        this.requested = requested;
    }

    public String getAccountNumber() {
        return accountNumber;
    }

    public BigDecimal getAvailable() {
        return available;
    }

    public BigDecimal getRequested() {
        return requested;
    }
}
