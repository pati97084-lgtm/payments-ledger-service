package io.github.pati97084.ledger.journal;

import io.github.pati97084.ledger.account.Account;
import io.github.pati97084.ledger.account.AccountRepository;
import io.github.pati97084.ledger.common.BusinessRuleException;
import io.github.pati97084.ledger.common.Money;
import io.github.pati97084.ledger.common.NotFoundException;
import io.github.pati97084.ledger.common.PageResponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Builds account statements from postings. Dates are interpreted in UTC.
 */
@Service
@Transactional(readOnly = true)
public class StatementService {

    static final long MAX_STATEMENT_DAYS = 366;

    private final AccountRepository accounts;
    private final PostingRepository postings;

    public StatementService(AccountRepository accounts, PostingRepository postings) {
        this.accounts = accounts;
        this.postings = postings;
    }

    public StatementResponse statement(Long accountId, LocalDate from, LocalDate to) {
        if (to.isBefore(from)) {
            throw new BusinessRuleException("'to' must not be before 'from'");
        }
        if (ChronoUnit.DAYS.between(from, to) >= MAX_STATEMENT_DAYS) {
            throw new BusinessRuleException("A statement can cover at most " + MAX_STATEMENT_DAYS + " days");
        }
        Account account = accounts.findById(accountId).orElseThrow(() -> new NotFoundException("Account", accountId));

        Instant start = from.atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant end = to.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        BigDecimal opening = postings.findFirstByAccountIdAndCreatedAtBeforeOrderByIdDesc(accountId, start)
                .map(Posting::getBalanceAfter)
                .orElse(Money.ZERO);
        List<Posting> period = postings.findForPeriod(accountId, start, end);

        BigDecimal credits = total(period, Direction.CREDIT);
        BigDecimal debits = total(period, Direction.DEBIT);
        BigDecimal closing = period.isEmpty() ? opening : period.get(period.size() - 1).getBalanceAfter();
        boolean reconciled = opening.add(credits).subtract(debits).compareTo(closing) == 0;

        return new StatementResponse(account.getId(), account.getAccountNumber(), account.getCurrency(), from, to,
                opening, credits, debits, closing, reconciled, period.stream().map(StatementLine::from).toList());
    }

    /** Most recent postings first. */
    public PageResponse<StatementLine> history(Long accountId, Pageable pageable) {
        if (!accounts.existsById(accountId)) {
            throw new NotFoundException("Account", accountId);
        }
        return PageResponse.from(postings.findByAccountIdOrderByIdDesc(accountId, pageable), StatementLine::from);
    }

    private static BigDecimal total(List<Posting> period, Direction direction) {
        return period.stream()
                .filter(posting -> posting.getDirection() == direction)
                .map(Posting::getAmount)
                .reduce(Money.ZERO, BigDecimal::add);
    }
}
