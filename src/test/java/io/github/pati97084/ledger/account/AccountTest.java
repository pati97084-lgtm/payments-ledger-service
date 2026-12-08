package io.github.pati97084.ledger.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.pati97084.ledger.common.BusinessRuleException;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class AccountTest {

    private static final Instant NOW = Instant.parse("2027-02-01T10:00:00Z");

    private Account customer() {
        return new Account("ACC000000001", "Ana Lopez", "USD", AccountType.CUSTOMER, NOW);
    }

    @Test
    void newAccountsAreActiveWithZeroBalance() {
        Account account = customer();

        assertThat(account.getStatus()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(account.getBalance()).isEqualByComparingTo("0");
        assertThat(account.isAllowNegative()).isFalse();
    }

    @Test
    void creditsAndDebitsMoveTheBalance() {
        Account account = customer();

        account.credit(new BigDecimal("100.00"), NOW);
        account.debit(new BigDecimal("30.25"), NOW);

        assertThat(account.getBalance()).isEqualByComparingTo("69.75");
    }

    @Test
    void frozenAccountsReceiveButCannotSend() {
        Account account = customer();
        account.freeze(NOW);

        account.credit(new BigDecimal("10.00"), NOW);

        assertThat(account.getBalance()).isEqualByComparingTo("10.00");
        assertThatThrownBy(() -> account.debit(new BigDecimal("1.00"), NOW))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("frozen");
    }

    @Test
    void onlyFrozenAccountsCanBeUnfrozen() {
        Account account = customer();

        assertThatThrownBy(() -> account.unfreeze(NOW)).isInstanceOf(BusinessRuleException.class);

        account.freeze(NOW);
        account.unfreeze(NOW);
        assertThat(account.getStatus()).isEqualTo(AccountStatus.ACTIVE);
    }

    @Test
    void closingRequiresZeroBalance() {
        Account account = customer();
        account.credit(new BigDecimal("5.00"), NOW);

        assertThatThrownBy(() -> account.close(NOW))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("still has a balance of 5.00");

        account.debit(new BigDecimal("5.00"), NOW);
        account.close(NOW);
        assertThat(account.getStatus()).isEqualTo(AccountStatus.CLOSED);
        assertThatThrownBy(() -> account.credit(BigDecimal.ONE, NOW)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void systemAccountsMayGoNegativeButNotClose() {
        Account clearing = new Account("SYS-USD-CLEARING", "Clearing", "USD", AccountType.SYSTEM, NOW);

        clearing.debit(new BigDecimal("50.00"), NOW);

        assertThat(clearing.isAllowNegative()).isTrue();
        assertThat(clearing.getBalance()).isEqualByComparingTo("-50.00");
        assertThatThrownBy(() -> clearing.close(NOW)).isInstanceOf(BusinessRuleException.class);
    }
}
