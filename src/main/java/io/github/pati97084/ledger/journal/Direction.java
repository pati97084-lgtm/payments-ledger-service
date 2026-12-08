package io.github.pati97084.ledger.journal;

/**
 * Side of a posting. Accounts in this ledger hold money owed to their owner, so a
 * credit increases the balance and a debit decreases it.
 */
public enum Direction {
    DEBIT,
    CREDIT;

    public Direction opposite() {
        return this == DEBIT ? CREDIT : DEBIT;
    }
}
