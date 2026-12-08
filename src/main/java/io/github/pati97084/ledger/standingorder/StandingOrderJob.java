package io.github.pati97084.ledger.standingorder;

import java.time.Clock;
import java.time.LocalDate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "ledger.scheduling.enabled", havingValue = "true", matchIfMissing = true)
public class StandingOrderJob {

    private static final Logger log = LoggerFactory.getLogger(StandingOrderJob.class);

    private final StandingOrderProcessor processor;
    private final Clock clock;

    public StandingOrderJob(StandingOrderProcessor processor, Clock clock) {
        this.processor = processor;
        this.clock = clock;
    }

    @Scheduled(cron = "${ledger.standing-orders.cron:0 0 6 * * *}", zone = "UTC")
    public void run() {
        ProcessingSummary summary = processor.processDue(LocalDate.now(clock));
        if (summary.succeeded() > 0 || summary.failed() > 0) {
            log.info("Standing orders for {}: {} paid, {} failed", summary.processedFor(), summary.succeeded(),
                    summary.failed());
        }
    }
}
