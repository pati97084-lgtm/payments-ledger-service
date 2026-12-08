package io.github.pati97084.ledger.hold;

import java.math.BigDecimal;
import java.time.Instant;

public record HoldResponse(
        String reference,
        Long accountId,
        String accountNumber,
        BigDecimal amount,
        BigDecimal capturedAmount,
        HoldStatus status,
        String description,
        String captureTransaction,
        Instant expiresAt,
        Instant createdAt,
        Instant updatedAt) {

    public static HoldResponse from(Hold hold) {
        return new HoldResponse(
                hold.getReference(),
                hold.getAccount().getId(),
                hold.getAccount().getAccountNumber(),
                hold.getAmount(),
                hold.getCapturedAmount(),
                hold.getStatus(),
                hold.getDescription(),
                hold.getCaptureEntry() == null ? null : hold.getCaptureEntry().getReference(),
                hold.getExpiresAt(),
                hold.getCreatedAt(),
                hold.getUpdatedAt());
    }
}
