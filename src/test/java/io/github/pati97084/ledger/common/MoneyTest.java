package io.github.pati97084.ledger.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class MoneyTest {

    private static final List<String> SUPPORTED = List.of("USD", "EUR", "JPY");

    @Test
    void normalisesCurrencyCodes() {
        assertThat(Money.currency(" usd ", SUPPORTED)).isEqualTo("USD");
    }

    @Test
    void rejectsUnknownAndUnsupportedCurrencies() {
        assertThatThrownBy(() -> Money.currency("XYZ", SUPPORTED))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Unknown currency XYZ");
        assertThatThrownBy(() -> Money.currency("GBP", SUPPORTED))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Currency GBP is not supported");
    }

    @Test
    void amountsAreStoredWithTwoDecimals() {
        assertThat(Money.positiveAmount(new BigDecimal("12.5"), "USD")).isEqualTo(new BigDecimal("12.50"));
        assertThat(Money.positiveAmount(new BigDecimal("7"), "USD")).isEqualTo(new BigDecimal("7.00"));
    }

    @Test
    void rejectsZeroAndNegativeAmounts() {
        assertThatThrownBy(() -> Money.positiveAmount(BigDecimal.ZERO, "USD"))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> Money.positiveAmount(new BigDecimal("-1.00"), "USD"))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void respectsCurrencyPrecision() {
        assertThatThrownBy(() -> Money.positiveAmount(new BigDecimal("1.005"), "USD"))
                .hasMessage("USD amounts allow at most 2 decimal places");
        assertThatThrownBy(() -> Money.positiveAmount(new BigDecimal("100.5"), "JPY"))
                .hasMessage("JPY amounts allow at most 0 decimal places");
        assertThat(Money.positiveAmount(new BigDecimal("100.00"), "JPY")).isEqualTo(new BigDecimal("100.00"));
    }
}
