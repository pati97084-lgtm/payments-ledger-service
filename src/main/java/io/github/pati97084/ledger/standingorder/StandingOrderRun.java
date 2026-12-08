package io.github.pati97084.ledger.standingorder;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;

/** One attempt to pay a standing order on a scheduled date. */
@Entity
@Table(name = "standing_order_runs")
public class StandingOrderRun {

    private static final int MAX_REASON_LENGTH = 255;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false)
    private StandingOrder order;

    @Column(name = "run_on", nullable = false)
    private LocalDate runOn;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RunOutcome outcome;

    @Column(name = "entry_reference", length = 36)
    private String entryReference;

    @Column(name = "failure_reason", length = MAX_REASON_LENGTH)
    private String failureReason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected StandingOrderRun() {
    }

    private StandingOrderRun(StandingOrder order, LocalDate runOn, RunOutcome outcome, String entryReference,
                             String failureReason, Instant now) {
        this.order = order;
        this.runOn = runOn;
        this.outcome = outcome;
        this.entryReference = entryReference;
        this.failureReason = failureReason == null || failureReason.length() <= MAX_REASON_LENGTH
                ? failureReason
                : failureReason.substring(0, MAX_REASON_LENGTH);
        this.createdAt = now;
    }

    public static StandingOrderRun succeeded(StandingOrder order, LocalDate runOn, String entryReference,
                                             Instant now) {
        return new StandingOrderRun(order, runOn, RunOutcome.SUCCEEDED, entryReference, null, now);
    }

    public static StandingOrderRun failed(StandingOrder order, LocalDate runOn, String reason, Instant now) {
        return new StandingOrderRun(order, runOn, RunOutcome.FAILED, null, reason, now);
    }

    public Long getId() {
        return id;
    }

    public StandingOrder getOrder() {
        return order;
    }

    public LocalDate getRunOn() {
        return runOn;
    }

    public RunOutcome getOutcome() {
        return outcome;
    }

    public String getEntryReference() {
        return entryReference;
    }

    public String getFailureReason() {
        return failureReason;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
