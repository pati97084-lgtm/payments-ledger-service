package io.github.pati97084.ledger.account;

public enum AccountType {
    /** A customer's wallet. */
    CUSTOMER,
    /** A merchant receiving payments. */
    MERCHANT,
    /** Internal account, e.g. clearing for money entering or leaving the ledger. */
    SYSTEM
}
