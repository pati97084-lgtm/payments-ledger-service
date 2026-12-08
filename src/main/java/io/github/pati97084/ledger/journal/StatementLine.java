package io.github.pati97084.ledger.journal;

import java.math.BigDecimal;
import java.time.Instant;

public record StatementLine(
        Instant postedAt,
        String transaction,
        EntryType type,
        String description,
        Direction direction,
        BigDecimal amount,
        BigDecimal balanceAfter) {

    public static StatementLine from(Posting posting) {
        JournalEntry entry = posting.getEntry();
        return new StatementLine(posting.getCreatedAt(), entry.getReference(), entry.getType(),
                entry.getDescription(), posting.getDirection(), posting.getAmount(), posting.getBalanceAfter());
    }
}
