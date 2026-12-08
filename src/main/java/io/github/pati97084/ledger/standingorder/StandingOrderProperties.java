package io.github.pati97084.ledger.standingorder;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * @param maxConsecutiveFailures failed payments in a row after which an order is suspended
 */
@ConfigurationProperties(prefix = "ledger.standing-orders")
public record StandingOrderProperties(@DefaultValue("3") int maxConsecutiveFailures) {

    public StandingOrderProperties {
        if (maxConsecutiveFailures < 1) {
            throw new IllegalArgumentException("ledger.standing-orders.max-consecutive-failures must be at least 1");
        }
    }
}
