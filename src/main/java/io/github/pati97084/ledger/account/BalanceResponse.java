package io.github.pati97084.ledger.account;

import java.math.BigDecimal;

/**
 * @param balance ledger balance: sum of all posted credits minus debits
 * @param held total of active authorisation holds
 * @param available what the owner can spend right now: balance minus held
 */
public record BalanceResponse(
        Long accountId,
        String accountNumber,
        String currency,
        BigDecimal balance,
        BigDecimal held,
        BigDecimal available) {
}
