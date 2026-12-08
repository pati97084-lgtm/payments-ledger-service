package io.github.pati97084.ledger.config;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * @param supportedCurrencies currencies accounts can be opened in; each needs a clearing account
 * @param defaultHoldExpiry how long an authorisation hold lasts when the client does not say
 * @param holdExpiryCheckInterval how often expired holds are released
 */
@ConfigurationProperties(prefix = "ledger")
public record LedgerProperties(
        @DefaultValue({"USD", "EUR", "GBP"}) List<String> supportedCurrencies,
        @DefaultValue("PT168H") Duration defaultHoldExpiry,
        @DefaultValue("PT1M") Duration holdExpiryCheckInterval) {
}
