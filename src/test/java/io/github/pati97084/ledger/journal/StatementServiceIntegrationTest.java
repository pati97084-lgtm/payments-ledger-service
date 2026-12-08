package io.github.pati97084.ledger.journal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.pati97084.ledger.account.AccountService;
import io.github.pati97084.ledger.account.AccountType;
import io.github.pati97084.ledger.account.OpenAccountRequest;
import io.github.pati97084.ledger.common.BusinessRuleException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class StatementServiceIntegrationTest {

    @Autowired
    private StatementService statements;

    @Autowired
    private AccountService accountService;

    @Autowired
    private TransactionService transactions;

    private final LocalDate today = LocalDate.now(ZoneOffset.UTC);

    @Test
    void statementTotalsReconcileWithBalances() {
        long alice = accountService.open(new OpenAccountRequest("Alice", "USD", AccountType.CUSTOMER)).id();
        long bob = accountService.open(new OpenAccountRequest("Bob", "USD", AccountType.CUSTOMER)).id();
        transactions.deposit(new DepositRequest(alice, new BigDecimal("200.00"), "Salary"), null);
        transactions.transfer(new TransferRequest(alice, bob, new BigDecimal("45.50"), "Groceries"), null);
        transactions.withdraw(new WithdrawalRequest(alice, new BigDecimal("20.00"), "ATM"), null);

        StatementResponse statement = statements.statement(alice, today, today);

        assertThat(statement.openingBalance()).isEqualByComparingTo("0.00");
        assertThat(statement.totalCredits()).isEqualByComparingTo("200.00");
        assertThat(statement.totalDebits()).isEqualByComparingTo("65.50");
        assertThat(statement.closingBalance()).isEqualByComparingTo("134.50");
        assertThat(statement.reconciled()).isTrue();
        assertThat(statement.lines()).extracting(StatementLine::description)
                .containsExactly("Salary", "Groceries", "ATM");
    }

    @Test
    void earlierPeriodHasNoActivity() {
        long alice = accountService.open(new OpenAccountRequest("Alice", "USD", AccountType.CUSTOMER)).id();
        transactions.deposit(new DepositRequest(alice, new BigDecimal("10.00"), null), null);

        StatementResponse statement = statements.statement(alice, today.minusDays(10), today.minusDays(1));

        assertThat(statement.lines()).isEmpty();
        assertThat(statement.closingBalance()).isEqualByComparingTo("0.00");
    }

    @Test
    void historyIsNewestFirst() {
        long alice = accountService.open(new OpenAccountRequest("Alice", "USD", AccountType.CUSTOMER)).id();
        transactions.deposit(new DepositRequest(alice, new BigDecimal("10.00"), "First"), null);
        transactions.deposit(new DepositRequest(alice, new BigDecimal("20.00"), "Second"), null);

        assertThat(statements.history(alice, PageRequest.of(0, 10)).content())
                .extracting(StatementLine::description)
                .containsExactly("Second", "First");
    }

    @Test
    void rejectsInvertedAndOverlongRanges() {
        long alice = accountService.open(new OpenAccountRequest("Alice", "USD", AccountType.CUSTOMER)).id();

        assertThatThrownBy(() -> statements.statement(alice, today, today.minusDays(1)))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> statements.statement(alice, today.minusDays(400), today))
                .isInstanceOf(BusinessRuleException.class);
    }
}
