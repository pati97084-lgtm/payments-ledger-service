package io.github.pati97084.ledger.hold;

import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Periodically releases holds that were neither captured nor released before expiring.
 */
@Component
@ConditionalOnProperty(name = "ledger.scheduling.enabled", havingValue = "true", matchIfMissing = true)
public class HoldExpiryJob {

    private static final Logger log = LoggerFactory.getLogger(HoldExpiryJob.class);

    private final HoldService holdService;
    private final Clock clock;

    public HoldExpiryJob(HoldService holdService, Clock clock) {
        this.holdService = holdService;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${ledger.hold-expiry-check-interval:PT1M}",
            initialDelayString = "${ledger.hold-expiry-check-interval:PT1M}")
    public void expireHolds() {
        int expired = holdService.expireDue(clock.instant());
        if (expired > 0) {
            log.info("Expired {} authorisation hold(s)", expired);
        }
    }
}
