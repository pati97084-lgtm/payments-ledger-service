package io.github.pati97084.ledger.account;

import java.math.BigDecimal;
import java.time.Instant;

public record AccountResponse(
        Long id,
        String accountNumber,
        String ownerName,
        String currency,
        AccountType type,
        AccountStatus status,
        BigDecimal balance,
        Instant createdAt,
        Instant updatedAt) {

    public static AccountResponse from(Account account) {
        return new AccountResponse(account.getId(), account.getAccountNumber(), account.getOwnerName(),
                account.getCurrency(), account.getType(), account.getStatus(), account.getBalance(),
                account.getCreatedAt(), account.getUpdatedAt());
    }
}
