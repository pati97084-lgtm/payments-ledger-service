package io.github.pati97084.ledger.account;

import io.github.pati97084.ledger.common.BusinessRuleException;
import io.github.pati97084.ledger.common.Money;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * A ledger account. The balance is only ever changed by postings, so it always equals
 * the sum of the account's credits minus its debits.
 */
@Entity
@Table(name = "accounts")
public class Account {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "account_number", nullable = false, length = 20, unique = true)
    private String accountNumber;

    @Column(name = "owner_name", nullable = false, length = 120)
    private String ownerName;

    @Column(nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(name = "account_type", nullable = false, length = 20)
    private AccountType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AccountStatus status;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal balance;

    @Column(name = "allow_negative", nullable = false)
    private boolean allowNegative;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private long version;

    protected Account() {
    }

    public Account(String accountNumber, String ownerName, String currency, AccountType type, Instant now) {
        this.accountNumber = accountNumber;
        this.ownerName = ownerName;
        this.currency = currency;
        this.type = type;
        this.status = AccountStatus.ACTIVE;
        this.balance = Money.ZERO;
        this.allowNegative = type == AccountType.SYSTEM;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void credit(BigDecimal amount, Instant now) {
        if (!canBeCredited()) {
            throw new BusinessRuleException("Account " + accountNumber + " is closed");
        }
        balance = balance.add(amount);
        updatedAt = now;
    }

    /**
     * Applies a debit. Callers check available funds first, because that check also
     * has to account for authorisation holds which the account itself does not know about.
     */
    public void debit(BigDecimal amount, Instant now) {
        if (!canBeDebited()) {
            throw new BusinessRuleException("Account " + accountNumber + " is " + status.name().toLowerCase()
                    + " and cannot be debited");
        }
        balance = balance.subtract(amount);
        updatedAt = now;
    }

    public boolean canBeDebited() {
        return status == AccountStatus.ACTIVE;
    }

    public boolean canBeCredited() {
        return status != AccountStatus.CLOSED;
    }

    public void freeze(Instant now) {
        if (status == AccountStatus.CLOSED) {
            throw new BusinessRuleException("Account " + accountNumber + " is closed");
        }
        status = AccountStatus.FROZEN;
        updatedAt = now;
    }

    public void unfreeze(Instant now) {
        if (status != AccountStatus.FROZEN) {
            throw new BusinessRuleException("Account " + accountNumber + " is not frozen");
        }
        status = AccountStatus.ACTIVE;
        updatedAt = now;
    }

    public void close(Instant now) {
        if (type == AccountType.SYSTEM) {
            throw new BusinessRuleException("System accounts cannot be closed");
        }
        if (balance.signum() != 0) {
            throw new BusinessRuleException("Account " + accountNumber + " still has a balance of "
                    + balance.toPlainString());
        }
        status = AccountStatus.CLOSED;
        updatedAt = now;
    }

    public Long getId() {
        return id;
    }

    public String getAccountNumber() {
        return accountNumber;
    }

    public String getOwnerName() {
        return ownerName;
    }

    public String getCurrency() {
        return currency;
    }

    public AccountType getType() {
        return type;
    }

    public AccountStatus getStatus() {
        return status;
    }

    public BigDecimal getBalance() {
        return balance;
    }

    public boolean isAllowNegative() {
        return allowNegative;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
