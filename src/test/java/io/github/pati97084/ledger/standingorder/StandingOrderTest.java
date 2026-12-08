package io.github.pati97084.ledger.standingorder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.pati97084.ledger.common.BusinessRuleException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class StandingOrderTest {

    private static final Instant NOW = Instant.parse("2027-03-01T06:00:00Z");
    private static final LocalDate START = LocalDate.of(2027, 3, 1);

    private StandingOrder weekly(LocalDate endOn) {
        return new StandingOrder("SOTEST00001", null, null, "USD", new BigDecimal("80.00"), null,
                StandingOrderFrequency.WEEKLY, START, endOn, NOW);
    }

    @Test
    void startsActiveAndDueOnItsStartDate() {
        StandingOrder order = weekly(null);

        assertThat(order.getStatus()).isEqualTo(StandingOrderStatus.ACTIVE);
        assertThat(order.isDue(START.minusDays(1))).isFalse();
        assertThat(order.isDue(START)).isTrue();
        assertThat(order.transferDescription()).isEqualTo("Standing order SOTEST00001");
    }

    @Test
    void successMovesToTheNextDateAndResetsFailures() {
        StandingOrder order = weekly(null);
        order.recordFailure(START, "No funds", 3, NOW);

        order.recordSuccess(START.plusWeeks(1), NOW);

        assertThat(order.getNextRunOn()).isEqualTo(START.plusWeeks(2));
        assertThat(order.getConsecutiveFailures()).isZero();
        assertThat(order.getLastError()).isNull();
    }

    @Test
    void repeatedFailuresSuspendTheOrder() {
        StandingOrder order = weekly(null);

        order.recordFailure(START, "No funds", 3, NOW);
        order.recordFailure(START.plusWeeks(1), "No funds", 3, NOW);
        assertThat(order.getStatus()).isEqualTo(StandingOrderStatus.ACTIVE);
        order.recordFailure(START.plusWeeks(2), "No funds", 3, NOW);

        assertThat(order.getStatus()).isEqualTo(StandingOrderStatus.SUSPENDED);
        assertThat(order.isDue(START.plusYears(1))).isFalse();
        assertThat(order.getNextRunOn()).isEqualTo(START.plusWeeks(3));
    }

    @Test
    void completesAfterTheLastDateBeforeTheEnd() {
        StandingOrder order = weekly(START.plusDays(10));

        order.recordSuccess(START, NOW);
        assertThat(order.getNextRunOn()).isEqualTo(START.plusWeeks(1));
        order.recordSuccess(START.plusWeeks(1), NOW);

        assertThat(order.getStatus()).isEqualTo(StandingOrderStatus.COMPLETED);
        assertThat(order.getNextRunOn()).isNull();
    }

    @Test
    void resumingSkipsDatesMissedWhilePaused() {
        StandingOrder order = weekly(null);
        order.pause(NOW);

        order.resume(START.plusDays(9), NOW);

        assertThat(order.getStatus()).isEqualTo(StandingOrderStatus.ACTIVE);
        assertThat(order.getNextRunOn()).isEqualTo(START.plusWeeks(2));
    }

    @Test
    void lifecycleRules() {
        StandingOrder order = weekly(null);

        assertThatThrownBy(() -> order.resume(START, NOW)).isInstanceOf(BusinessRuleException.class);
        order.pause(NOW);
        assertThatThrownBy(() -> order.pause(NOW)).hasMessageContaining("Only active standing orders");
        order.cancel(NOW);
        assertThat(order.getNextRunOn()).isNull();
        assertThatThrownBy(() -> order.cancel(NOW)).hasMessage("Standing order SOTEST00001 is already CANCELLED");
        assertThatThrownBy(() -> new StandingOrder("SOTEST00002", null, null, "USD", BigDecimal.TEN, null,
                StandingOrderFrequency.DAILY, START, START.minusDays(1), NOW))
                .hasMessage("endOn must not be before startOn");
    }

    @Test
    void longErrorsAreTruncated() {
        StandingOrder order = weekly(null);

        order.recordFailure(START, "x".repeat(400), 3, NOW);

        assertThat(order.getLastError()).hasSize(255).endsWith("...");
    }
}
