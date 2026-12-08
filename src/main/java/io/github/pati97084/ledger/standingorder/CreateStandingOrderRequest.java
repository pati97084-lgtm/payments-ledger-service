package io.github.pati97084.ledger.standingorder;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * @param startOn first payment date (UTC); monthly orders keep this day of the month
 * @param endOn optional last possible payment date
 */
public record CreateStandingOrderRequest(
        @NotNull Long fromAccountId,
        @NotNull Long toAccountId,
        @NotNull @DecimalMin("0.01") @Digits(integer = 17, fraction = 2) BigDecimal amount,
        @NotNull StandingOrderFrequency frequency,
        @NotNull LocalDate startOn,
        LocalDate endOn,
        @Size(max = 255) String description) {
}
