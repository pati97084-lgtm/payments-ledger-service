package io.github.pati97084.ledger.standingorder;

import java.time.LocalDate;

/** Result of one pass over due standing orders. */
public record ProcessingSummary(LocalDate processedFor, int succeeded, int failed) {
}
