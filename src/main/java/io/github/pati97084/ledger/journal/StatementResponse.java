package io.github.pati97084.ledger.journal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Account activity for a date range.
 *
 * @param reconciled whether opening balance + credits - debits equals the closing balance
 */
public record StatementResponse(
        Long accountId,
        String accountNumber,
        String currency,
        LocalDate from,
        LocalDate to,
        BigDecimal openingBalance,
        BigDecimal totalCredits,
        BigDecimal totalDebits,
        BigDecimal closingBalance,
        boolean reconciled,
        List<StatementLine> lines) {

    public StatementResponse {
        lines = List.copyOf(lines);
    }
}
