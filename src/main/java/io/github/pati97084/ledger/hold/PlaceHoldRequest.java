package io.github.pati97084.ledger.hold;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/**
 * @param expiresInMinutes optional lifetime of the hold; defaults to {@code ledger.default-hold-expiry}
 */
public record PlaceHoldRequest(
        @NotNull Long accountId,
        @NotNull @DecimalMin("0.01") @Digits(integer = 17, fraction = 2) BigDecimal amount,
        @Size(max = 255) String description,
        @Min(1) @Max(43_200) Integer expiresInMinutes) {
}
