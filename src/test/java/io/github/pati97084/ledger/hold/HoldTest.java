package io.github.pati97084.ledger.hold;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.pati97084.ledger.account.Account;
import io.github.pati97084.ledger.account.AccountType;
import io.github.pati97084.ledger.common.BusinessRuleException;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class HoldTest {

    private static final Instant NOW = Instant.parse("2027-02-01T10:00:00Z");

    private Hold hold(String amount) {
        Account account = new Account("AC0000000001", "Ana", "USD", AccountType.CUSTOMER, NOW);
        return new Hold("hold-1", account, new BigDecimal(amount), "Hotel deposit", NOW.plus(Duration.ofHours(1)), NOW);
    }

    @Test
    void partialCaptureRecordsCapturedAmount() {
        Hold hold = hold("80.00");

        hold.capture(new BigDecimal("65.40"), NOW);

        assertThat(hold.getStatus()).isEqualTo(HoldStatus.CAPTURED);
        assertThat(hold.getCapturedAmount()).isEqualByComparingTo("65.40");
    }

    @Test
    void cannotCaptureMoreThanHeld() {
        Hold hold = hold("80.00");

        assertThatThrownBy(() -> hold.capture(new BigDecimal("80.01"), NOW))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("only 80.00 is held");
        assertThat(hold.getStatus()).isEqualTo(HoldStatus.ACTIVE);
    }

    @Test
    void releasedHoldsCannotBeCapturedOrReleasedAgain() {
        Hold hold = hold("20.00");
        hold.release(NOW);

        assertThatThrownBy(() -> hold.release(NOW)).hasMessageContaining("is RELEASED");
        assertThatThrownBy(() -> hold.capture(BigDecimal.ONE, NOW)).hasMessageContaining("is RELEASED");
    }

    @Test
    void expiredHoldsCannotBeCaptured() {
        Hold hold = hold("20.00");
        Instant later = NOW.plus(Duration.ofHours(2));

        assertThat(hold.isExpiredAt(later)).isTrue();
        assertThatThrownBy(() -> hold.capture(BigDecimal.ONE, later)).hasMessageContaining("expired");

        hold.expire(later);
        assertThat(hold.getStatus()).isEqualTo(HoldStatus.EXPIRED);
    }
}
