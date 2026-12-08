package io.github.pati97084.ledger.hold;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/**
 * @param amount amount to capture; omit to capture the full hold
 */
public record CaptureHoldRequest(
        @NotNull Long destinationAccountId,
        @DecimalMin("0.01") @Digits(integer = 17, fraction = 2) BigDecimal amount) {
}
