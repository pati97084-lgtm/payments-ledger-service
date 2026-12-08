package io.github.pati97084.ledger.standingorder;

import io.github.pati97084.ledger.journal.PostedTransaction;
import io.github.pati97084.ledger.journal.TransactionService;
import io.github.pati97084.ledger.journal.TransferRequest;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Pays one scheduled date of one order, each in its own transaction so a failed payment
 * never affects other orders. Transfers use an idempotency key derived from the order and
 * date, so even a retry after a crash cannot pay the same date twice.
 */
@Component
public class StandingOrderExecutor {

    private final StandingOrderRepository orders;
    private final StandingOrderRunRepository runs;
    private final TransactionService transactions;
    private final StandingOrderProperties properties;
    private final Clock clock;

    public StandingOrderExecutor(StandingOrderRepository orders, StandingOrderRunRepository runs,
                                 TransactionService transactions, StandingOrderProperties properties, Clock clock) {
        this.orders = orders;
        this.runs = runs;
        this.transactions = transactions;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * Pays the order's next date if it is due by {@code today}. Returns false when there
     * was nothing to pay. Payment errors propagate so the caller can record them.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean payNextIfDue(Long orderId, LocalDate today) {
        StandingOrder order = orders.findByIdForUpdate(orderId).orElse(null);
        if (order == null || !order.isDue(today)) {
            return false;
        }
        LocalDate runOn = order.getNextRunOn();
        PostedTransaction posted = transactions.transfer(new TransferRequest(
                order.getSourceAccount().getId(),
                order.getDestinationAccount().getId(),
                order.getAmount(),
                order.transferDescription()), idempotencyKey(order, runOn));

        Instant now = clock.instant();
        runs.save(StandingOrderRun.succeeded(order, runOn, posted.transaction().reference(), now));
        order.recordSuccess(runOn, now);
        return true;
    }

    /** Records that the order's next date could not be paid and moves past it. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordFailure(Long orderId, LocalDate today, String reason) {
        StandingOrder order = orders.findByIdForUpdate(orderId).orElse(null);
        if (order == null || !order.isDue(today)) {
            return;
        }
        Instant now = clock.instant();
        LocalDate runOn = order.getNextRunOn();
        runs.save(StandingOrderRun.failed(order, runOn, reason, now));
        order.recordFailure(runOn, reason, properties.maxConsecutiveFailures(), now);
    }

    static String idempotencyKey(StandingOrder order, LocalDate runOn) {
        return "standing-order:" + order.getReference() + ":" + runOn;
    }
}
