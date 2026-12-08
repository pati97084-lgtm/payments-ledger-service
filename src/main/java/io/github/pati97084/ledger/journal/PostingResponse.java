package io.github.pati97084.ledger.journal;

import java.math.BigDecimal;

public record PostingResponse(
        Long accountId,
        String accountNumber,
        Direction direction,
        BigDecimal amount,
        BigDecimal balanceAfter) {

    public static PostingResponse from(Posting posting) {
        return new PostingResponse(posting.getAccount().getId(), posting.getAccount().getAccountNumber(),
                posting.getDirection(), posting.getAmount(), posting.getBalanceAfter());
    }
}
