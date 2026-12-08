package io.github.pati97084.ledger.standingorder;

import io.github.pati97084.ledger.account.Account;
import io.github.pati97084.ledger.common.BusinessRuleException;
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
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * A recurring transfer of a fixed amount between two accounts.
 *
 * <p>Each scheduled date is attempted once. If the payment fails (for example for lack of
 * funds) that date is skipped, the failure is recorded and the order moves on to its next
 * date; after too many failures in a row it is suspended until someone resumes it.
 */
@Entity
@Table(name = "standing_orders")
public class StandingOrder {

    private static final int MAX_ERROR_LENGTH = 255;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 20, unique = true)
    private String reference;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "source_account_id", nullable = false)
    private Account sourceAccount;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "destination_account_id", nullable = false)
    private Account destinationAccount;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(length = 255)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private StandingOrderFrequency frequency;

    @Column(name = "anchor_day", nullable = false)
    private int anchorDay;

    @Column(name = "start_on", nullable = false)
    private LocalDate startOn;

    @Column(name = "end_on")
    private LocalDate endOn;

    /** Next date to pay; null once the order is finished. */
    @Column(name = "next_run_on")
    private LocalDate nextRunOn;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StandingOrderStatus status;

    @Column(name = "consecutive_failures", nullable = false)
    private int consecutiveFailures;

    @Column(name = "last_error", length = MAX_ERROR_LENGTH)
    private String lastError;

    @Column(name = "last_run_at")
    private Instant lastRunAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private long version;

    protected StandingOrder() {
    }

    public StandingOrder(String reference, Account sourceAccount, Account destinationAccount, String currency,
                         BigDecimal amount, String description, StandingOrderFrequency frequency,
                         LocalDate startOn, LocalDate endOn, Instant now) {
        if (endOn != null && endOn.isBefore(startOn)) {
            throw new BusinessRuleException("endOn must not be before startOn");
        }
        this.reference = reference;
        this.sourceAccount = sourceAccount;
        this.destinationAccount = destinationAccount;
        this.currency = currency;
        this.amount = amount;
        this.description = description;
        this.frequency = frequency;
        this.anchorDay = startOn.getDayOfMonth();
        this.startOn = startOn;
        this.endOn = endOn;
        this.nextRunOn = startOn;
        this.status = StandingOrderStatus.ACTIVE;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public boolean isDue(LocalDate today) {
        return status == StandingOrderStatus.ACTIVE && nextRunOn != null && !nextRunOn.isAfter(today);
    }

    public void recordSuccess(LocalDate runOn, Instant now) {
        consecutiveFailures = 0;
        lastError = null;
        lastRunAt = now;
        advancePast(runOn, now);
    }

    /** Skips this date; suspends the order once {@code maxConsecutiveFailures} is reached. */
    public void recordFailure(LocalDate runOn, String error, int maxConsecutiveFailures, Instant now) {
        consecutiveFailures++;
        lastError = truncate(error);
        lastRunAt = now;
        advancePast(runOn, now);
        if (status == StandingOrderStatus.ACTIVE && consecutiveFailures >= maxConsecutiveFailures) {
            status = StandingOrderStatus.SUSPENDED;
        }
    }

    public void pause(Instant now) {
        if (status != StandingOrderStatus.ACTIVE) {
            throw new BusinessRuleException("Only active standing orders can be paused, this one is " + status);
        }
        status = StandingOrderStatus.PAUSED;
        updatedAt = now;
    }

    /**
     * Reactivates a paused or suspended order. Dates missed in the meantime are skipped,
     * not paid late.
     */
    public void resume(LocalDate today, Instant now) {
        if (status != StandingOrderStatus.PAUSED && status != StandingOrderStatus.SUSPENDED) {
            throw new BusinessRuleException("Only paused or suspended standing orders can be resumed, this one is "
                    + status);
        }
        consecutiveFailures = 0;
        status = StandingOrderStatus.ACTIVE;
        updatedAt = now;
        LocalDate next = ScheduleCalculator.firstOnOrAfter(nextRunOn, frequency, anchorDay, today);
        scheduleOrComplete(next);
    }

    public void cancel(Instant now) {
        if (status.isFinished()) {
            throw new BusinessRuleException("Standing order " + reference + " is already " + status);
        }
        status = StandingOrderStatus.CANCELLED;
        nextRunOn = null;
        updatedAt = now;
    }

    private void advancePast(LocalDate runOn, Instant now) {
        updatedAt = now;
        scheduleOrComplete(ScheduleCalculator.next(runOn, frequency, anchorDay));
    }

    private void scheduleOrComplete(LocalDate next) {
        if (endOn != null && next.isAfter(endOn)) {
            status = StandingOrderStatus.COMPLETED;
            nextRunOn = null;
        } else {
            nextRunOn = next;
        }
    }

    public String transferDescription() {
        return description != null ? description : "Standing order " + reference;
    }

    private static String truncate(String value) {
        if (value == null || value.length() <= MAX_ERROR_LENGTH) {
            return value;
        }
        return value.substring(0, MAX_ERROR_LENGTH - 3) + "...";
    }

    public Long getId() {
        return id;
    }

    public String getReference() {
        return reference;
    }

    public Account getSourceAccount() {
        return sourceAccount;
    }

    public Account getDestinationAccount() {
        return destinationAccount;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrency() {
        return currency;
    }

    public String getDescription() {
        return description;
    }

    public StandingOrderFrequency getFrequency() {
        return frequency;
    }

    public int getAnchorDay() {
        return anchorDay;
    }

    public LocalDate getStartOn() {
        return startOn;
    }

    public LocalDate getEndOn() {
        return endOn;
    }

    public LocalDate getNextRunOn() {
        return nextRunOn;
    }

    public StandingOrderStatus getStatus() {
        return status;
    }

    public int getConsecutiveFailures() {
        return consecutiveFailures;
    }

    public String getLastError() {
        return lastError;
    }

    public Instant getLastRunAt() {
        return lastRunAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
