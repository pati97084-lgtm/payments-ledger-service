package io.github.pati97084.ledger.hold;

import io.github.pati97084.ledger.account.Account;
import io.github.pati97084.ledger.common.BusinessRuleException;
import io.github.pati97084.ledger.journal.JournalEntry;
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

/**
 * An authorisation hold: money reserved on an account (for example when a card payment is
 * authorised) that is later captured, released, or expires.
 */
@Entity
@Table(name = "holds")
public class Hold {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 36, unique = true)
    private String reference;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id", nullable = false)
    private Account account;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(name = "captured_amount", precision = 19, scale = 2)
    private BigDecimal capturedAmount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private HoldStatus status;

    @Column(length = 255)
    private String description;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "capture_entry_id")
    private JournalEntry captureEntry;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private long version;

    protected Hold() {
    }

    public Hold(String reference, Account account, BigDecimal amount, String description,
                Instant expiresAt, Instant now) {
        this.reference = reference;
        this.account = account;
        this.amount = amount;
        this.description = description;
        this.expiresAt = expiresAt;
        this.status = HoldStatus.ACTIVE;
        this.createdAt = now;
        this.updatedAt = now;
    }

    /**
     * Marks the hold as captured for {@code captureAmount}, which may be less than the
     * held amount (the rest is released). Must happen before the capture is posted so
     * the hold no longer reduces the available balance.
     */
    public void capture(BigDecimal captureAmount, Instant now) {
        requireActive(now);
        if (captureAmount.compareTo(amount) > 0) {
            throw new BusinessRuleException("Cannot capture " + captureAmount.toPlainString()
                    + ", only " + amount.toPlainString() + " is held");
        }
        status = HoldStatus.CAPTURED;
        capturedAmount = captureAmount;
        updatedAt = now;
    }

    public void linkCaptureEntry(JournalEntry entry) {
        this.captureEntry = entry;
    }

    public void release(Instant now) {
        requireActive(now);
        status = HoldStatus.RELEASED;
        updatedAt = now;
    }

    public void expire(Instant now) {
        if (status != HoldStatus.ACTIVE) {
            throw new BusinessRuleException("Hold " + reference + " is " + status);
        }
        status = HoldStatus.EXPIRED;
        updatedAt = now;
    }

    public boolean isExpiredAt(Instant now) {
        return !now.isBefore(expiresAt);
    }

    private void requireActive(Instant now) {
        if (status != HoldStatus.ACTIVE) {
            throw new BusinessRuleException("Hold " + reference + " is " + status);
        }
        if (isExpiredAt(now)) {
            throw new BusinessRuleException("Hold " + reference + " expired at " + expiresAt);
        }
    }

    public Long getId() {
        return id;
    }

    public String getReference() {
        return reference;
    }

    public Account getAccount() {
        return account;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public BigDecimal getCapturedAmount() {
        return capturedAmount;
    }

    public HoldStatus getStatus() {
        return status;
    }

    public String getDescription() {
        return description;
    }

    public JournalEntry getCaptureEntry() {
        return captureEntry;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
