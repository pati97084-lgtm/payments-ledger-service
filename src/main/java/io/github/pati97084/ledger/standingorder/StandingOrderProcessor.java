package io.github.pati97084.ledger.standingorder;

import io.github.pati97084.ledger.common.BusinessRuleException;
import io.github.pati97084.ledger.common.ConflictException;
import io.github.pati97084.ledger.common.NotFoundException;
import java.time.LocalDate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Pays every standing order that is due. If processing was down for a while, an order
 * can have several dates outstanding; they are paid oldest first, up to a safety limit
 * per order and pass.
 */
@Service
public class StandingOrderProcessor {

    static final int MAX_DATES_PER_ORDER = 400;

    private static final Logger log = LoggerFactory.getLogger(StandingOrderProcessor.class);

    private final StandingOrderRepository orders;
    private final StandingOrderExecutor executor;

    public StandingOrderProcessor(StandingOrderRepository orders, StandingOrderExecutor executor) {
        this.orders = orders;
        this.executor = executor;
    }

    public ProcessingSummary processDue(LocalDate today) {
        int succeeded = 0;
        int failed = 0;
        for (Long orderId : orders.findDueIds(StandingOrderStatus.ACTIVE, today)) {
            for (int i = 0; i < MAX_DATES_PER_ORDER; i++) {
                try {
                    if (!executor.payNextIfDue(orderId, today)) {
                        break;
                    }
                    succeeded++;
                } catch (BusinessRuleException | NotFoundException | ConflictException e) {
                    log.info("Standing order {} payment failed: {}", orderId, e.getMessage());
                    executor.recordFailure(orderId, today, e.getMessage());
                    failed++;
                }
            }
        }
        return new ProcessingSummary(today, succeeded, failed);
    }
}
