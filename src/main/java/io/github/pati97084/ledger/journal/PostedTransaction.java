package io.github.pati97084.ledger.journal;

/**
 * A transaction returned by a money-moving call, and whether it was replayed from an
 * earlier request with the same idempotency key rather than newly posted.
 */
public record PostedTransaction(TransactionResponse transaction, boolean replayed) {
}
