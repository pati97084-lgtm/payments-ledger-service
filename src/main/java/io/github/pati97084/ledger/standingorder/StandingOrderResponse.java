package io.github.pati97084.ledger.standingorder;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record StandingOrderResponse(
        String reference,
        Long fromAccountId,
        String fromAccountNumber,
        Long toAccountId,
        String toAccountNumber,
        BigDecimal amount,
        String currency,
        String description,
        StandingOrderFrequency frequency,
        LocalDate startOn,
        LocalDate endOn,
        LocalDate nextRunOn,
        StandingOrderStatus status,
        int consecutiveFailures,
        String lastError,
        Instant lastRunAt,
        Instant createdAt) {

    public static StandingOrderResponse from(StandingOrder order) {
        return new StandingOrderResponse(
                order.getReference(),
                order.getSourceAccount().getId(),
                order.getSourceAccount().getAccountNumber(),
                order.getDestinationAccount().getId(),
                order.getDestinationAccount().getAccountNumber(),
                order.getAmount(),
                order.getCurrency(),
                order.getDescription(),
                order.getFrequency(),
                order.getStartOn(),
                order.getEndOn(),
                order.getNextRunOn(),
                order.getStatus(),
                order.getConsecutiveFailures(),
                order.getLastError(),
                order.getLastRunAt(),
                order.getCreatedAt());
    }
}
