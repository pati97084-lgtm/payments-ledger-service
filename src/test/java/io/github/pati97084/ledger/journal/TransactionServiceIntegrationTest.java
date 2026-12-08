package io.github.pati97084.ledger.journal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.pati97084.ledger.account.AccountRepository;
import io.github.pati97084.ledger.account.AccountService;
import io.github.pati97084.ledger.account.AccountType;
import io.github.pati97084.ledger.account.OpenAccountRequest;
import io.github.pati97084.ledger.common.BusinessRuleException;
import io.github.pati97084.ledger.common.ConflictException;
import io.github.pati97084.ledger.common.InsufficientFundsException;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * Exercises the posting engine against the real schema. Each test runs in a transaction
 * that is rolled back afterwards.
 */
@SpringBootTest
@Transactional
class TransactionServiceIntegrationTest {

    @Autowired
    private AccountService accountService;

    @Autowired
    private TransactionService transactions;

    @Autowired
    private AccountRepository accounts;

    private long open(String owner, String currency) {
        return accountService.open(new OpenAccountRequest(owner, currency, AccountType.CUSTOMER)).id();
    }

    private void deposit(long accountId, String amount) {
        transactions.deposit(new DepositRequest(accountId, new BigDecimal(amount), null), null);
    }

    private BigDecimal balanceOf(long accountId) {
        return accounts.findById(accountId).orElseThrow().getBalance();
    }

    private BigDecimal clearingBalance() {
        return accounts.findByAccountNumber("SYS-USD-CLEARING").orElseThrow().getBalance();
    }

    @Test
    void depositCreditsCustomerAndDebitsClearing() {
        long alice = open("Alice", "USD");
        BigDecimal clearingBefore = clearingBalance();

        PostedTransaction posted = transactions.deposit(
                new DepositRequest(alice, new BigDecimal("250"), "Card top-up"), null);

        assertThat(balanceOf(alice)).isEqualByComparingTo("250.00");
        assertThat(clearingBalance()).isEqualByComparingTo(clearingBefore.subtract(new BigDecimal("250")));
        assertThat(posted.transaction().type()).isEqualTo(EntryType.DEPOSIT);
        assertThat(posted.transaction().description()).isEqualTo("Card top-up");
        assertThat(posted.transaction().postings()).hasSize(2);
    }

    @Test
    void transferMovesMoneyAndEveryEntryBalances() {
        long alice = open("Alice", "USD");
        long bob = open("Bob", "USD");
        deposit(alice, "100.00");

        PostedTransaction posted = transactions.transfer(
                new TransferRequest(alice, bob, new BigDecimal("40.10"), "Dinner"), null);

        assertThat(balanceOf(alice)).isEqualByComparingTo("59.90");
        assertThat(balanceOf(bob)).isEqualByComparingTo("40.10");
        BigDecimal net = posted.transaction().postings().stream()
                .map(p -> p.direction() == Direction.CREDIT ? p.amount() : p.amount().negate())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(net).isEqualByComparingTo("0");
        assertThat(posted.transaction().postings())
                .extracting(PostingResponse::balanceAfter)
                .usingElementComparator(BigDecimal::compareTo)
                .containsExactly(new BigDecimal("59.90"), new BigDecimal("40.10"));
    }

    @Test
    void transferBeyondAvailableBalanceIsRejected() {
        long alice = open("Alice", "USD");
        long bob = open("Bob", "USD");
        deposit(alice, "10.00");

        assertThatThrownBy(() -> transactions.transfer(new TransferRequest(alice, bob, new BigDecimal("10.01"), null), null))
                .isInstanceOf(InsufficientFundsException.class)
                .hasMessageContaining("has 10.00 available, 10.01 requested");
        assertThat(balanceOf(alice)).isEqualByComparingTo("10.00");
    }

    @Test
    void retriedTransferWithSameKeyIsAppliedOnce() {
        long alice = open("Alice", "USD");
        long bob = open("Bob", "USD");
        deposit(alice, "100.00");
        TransferRequest request = new TransferRequest(alice, bob, new BigDecimal("25"), "Rent share");

        PostedTransaction first = transactions.transfer(request, "order-7781");
        PostedTransaction retry = transactions.transfer(
                new TransferRequest(alice, bob, new BigDecimal("25.00"), "Rent share"), "order-7781");

        assertThat(first.replayed()).isFalse();
        assertThat(retry.replayed()).isTrue();
        assertThat(retry.transaction().reference()).isEqualTo(first.transaction().reference());
        assertThat(balanceOf(alice)).isEqualByComparingTo("75.00");
    }

    @Test
    void reusingKeyForDifferentRequestIsConflict() {
        long alice = open("Alice", "USD");
        long bob = open("Bob", "USD");
        deposit(alice, "100.00");
        transactions.transfer(new TransferRequest(alice, bob, new BigDecimal("25"), null), "order-7782");

        assertThatThrownBy(() -> transactions.transfer(
                new TransferRequest(alice, bob, new BigDecimal("30"), null), "order-7782"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already used for a different request");
    }

    @Test
    void reversalRestoresBalancesAndCanOnlyHappenOnce() {
        long alice = open("Alice", "USD");
        long bob = open("Bob", "USD");
        deposit(alice, "100.00");
        String reference = transactions.transfer(
                new TransferRequest(alice, bob, new BigDecimal("60"), null), null).transaction().reference();

        TransactionResponse reversal = transactions.reverse(reference);

        assertThat(reversal.type()).isEqualTo(EntryType.REVERSAL);
        assertThat(reversal.reversalOf()).isEqualTo(reference);
        assertThat(balanceOf(alice)).isEqualByComparingTo("100.00");
        assertThat(balanceOf(bob)).isEqualByComparingTo("0.00");
        assertThat(transactions.get(reference).reversed()).isTrue();
        assertThatThrownBy(() -> transactions.reverse(reference)).isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> transactions.reverse(reversal.reference()))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void reversalNeedsFundsStillAvailable() {
        long alice = open("Alice", "USD");
        long bob = open("Bob", "USD");
        deposit(alice, "50.00");
        String reference = transactions.transfer(
                new TransferRequest(alice, bob, new BigDecimal("50"), null), null).transaction().reference();
        transactions.withdraw(new WithdrawalRequest(bob, new BigDecimal("45"), null), null);

        assertThatThrownBy(() -> transactions.reverse(reference)).isInstanceOf(InsufficientFundsException.class);
    }

    @Test
    void accountsInDifferentCurrenciesCannotTrade() {
        long dollars = open("Alice", "USD");
        long euros = open("Bob", "EUR");
        deposit(dollars, "20.00");

        assertThatThrownBy(() -> transactions.transfer(new TransferRequest(dollars, euros, new BigDecimal("5"), null), null))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("must share a currency");
    }

    @Test
    void frozenAccountsCannotSendButCanReceive() {
        long alice = open("Alice", "USD");
        long bob = open("Bob", "USD");
        deposit(alice, "20.00");
        deposit(bob, "5.00");
        accountService.freeze(alice);

        assertThatThrownBy(() -> transactions.transfer(new TransferRequest(alice, bob, new BigDecimal("5"), null), null))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("frozen");

        transactions.transfer(new TransferRequest(bob, alice, new BigDecimal("1.00"), null), null);
        assertThat(balanceOf(alice)).isEqualByComparingTo("21.00");
    }

    @Test
    void transfersToTheSameAccountAreRejected() {
        long alice = open("Alice", "USD");

        assertThatThrownBy(() -> transactions.transfer(new TransferRequest(alice, alice, BigDecimal.ONE, null), null))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void tooManyDecimalPlacesAreRejected() {
        long alice = open("Alice", "USD");

        assertThatThrownBy(() -> deposit(alice, "1.001"))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("at most 2 decimal places");
    }
}
