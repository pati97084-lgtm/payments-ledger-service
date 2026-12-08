package io.github.pati97084.ledger.standingorder;

public enum StandingOrderStatus {
    /** Runs on its schedule. */
    ACTIVE,
    /** Stopped by the customer; can be resumed. */
    PAUSED,
    /** Stopped automatically after repeated failures; can be resumed. */
    SUSPENDED,
    /** Reached its end date. */
    COMPLETED,
    /** Cancelled for good. */
    CANCELLED;

    public boolean isFinished() {
        return this == COMPLETED || this == CANCELLED;
    }
}
