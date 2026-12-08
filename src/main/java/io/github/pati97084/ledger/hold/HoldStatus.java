package io.github.pati97084.ledger.hold;

public enum HoldStatus {
    /** Funds are reserved and reduce the available balance. */
    ACTIVE,
    /** Funds were taken (fully or partly); any remainder was released. */
    CAPTURED,
    /** Released by the client before capture. */
    RELEASED,
    /** Released automatically after the expiry time. */
    EXPIRED
}
