package io.github.pati97084.ledger.journal;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record TransactionResponse(
        String reference,
        EntryType type,
        String currency,
        BigDecimal amount,
        String description,
        boolean reversed,
        String reversalOf,
        List<PostingResponse> postings,
        Instant createdAt) {

    public static TransactionResponse from(JournalEntry entry) {
        return new TransactionResponse(
                entry.getReference(),
                entry.getType(),
                entry.getCurrency(),
                entry.getAmount(),
                entry.getDescription(),
                entry.isReversed(),
                entry.getReversalOf() == null ? null : entry.getReversalOf().getReference(),
                entry.getPostings().stream().map(PostingResponse::from).toList(),
                entry.getCreatedAt());
    }
}
