package io.github.pati97084.ledger.account;

public enum AccountStatus {
    /** Can send and receive money. */
    ACTIVE,
    /** Can receive money but not send it, e.g. during a fraud review. */
    FROZEN,
    /** Permanently closed; no further postings. */
    CLOSED
}
