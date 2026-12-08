package io.github.pati97084.ledger.account;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record OpenAccountRequest(
        @NotBlank @Size(max = 120) String ownerName,
        @NotBlank @Size(min = 3, max = 3) String currency,
        @NotNull AccountType type) {
}
