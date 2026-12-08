package io.github.pati97084.ledger.standingorder;

import java.time.Instant;
import java.time.LocalDate;

public record StandingOrderRunResponse(
        LocalDate runOn,
        RunOutcome outcome,
        String transactionReference,
        String failureReason,
        Instant createdAt) {

    public static StandingOrderRunResponse from(StandingOrderRun run) {
        return new StandingOrderRunResponse(run.getRunOn(), run.getOutcome(), run.getEntryReference(),
                run.getFailureReason(), run.getCreatedAt());
    }
}
