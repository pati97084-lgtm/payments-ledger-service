package io.github.pati97084.ledger.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Background jobs can be switched off with {@code ledger.scheduling.enabled=false}, for
 * example when several instances run and only one should do housekeeping.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "ledger.scheduling.enabled", havingValue = "true", matchIfMissing = true)
public class SchedulingConfig {
}
