package io.github.pati97084.ledger.journal;

import io.github.pati97084.ledger.account.Account;
import io.github.pati97084.ledger.common.ConflictException;
import jakarta.persistence.CascadeType;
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
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * One balanced business event (a transfer, deposit, reversal...) made up of postings
 * whose debits and credits sum to the same amount. Entries are never edited; mistakes
 * are corrected with a reversing entry.
 */
@Entity
@Table(name = "journal_entries")
public class JournalEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 36, unique = true)
    private String reference;

    @Enumerated(EnumType.STRING)
    @Column(name = "entry_type", nullable = false, length = 20)
    private EntryType type;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(length = 255)
    private String description;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reversal_of_id")
    private JournalEntry reversalOf;

    @Column(nullable = false)
    private boolean reversed;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @OneToMany(mappedBy = "entry", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<Posting> postings = new ArrayList<>();

    @Version
    private long version;

    protected JournalEntry() {
    }

    public JournalEntry(String reference, EntryType type, String currency, BigDecimal amount,
                        String description, JournalEntry reversalOf, Instant createdAt) {
        this.reference = reference;
        this.type = type;
        this.currency = currency;
        this.amount = amount;
        this.description = description;
        this.reversalOf = reversalOf;
        this.createdAt = createdAt;
    }

    public Posting addPosting(Account account, Direction direction, BigDecimal postingAmount, BigDecimal balanceAfter) {
        Posting posting = new Posting(this, account, direction, postingAmount, balanceAfter, createdAt);
        postings.add(posting);
        return posting;
    }

    public void markReversed() {
        if (reversed) {
            throw new ConflictException("Entry " + reference + " has already been reversed");
        }
        reversed = true;
    }

    public boolean isReversal() {
        return reversalOf != null;
    }

    public Long getId() {
        return id;
    }

    public String getReference() {
        return reference;
    }

    public EntryType getType() {
        return type;
    }

    public String getCurrency() {
        return currency;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getDescription() {
        return description;
    }

    public JournalEntry getReversalOf() {
        return reversalOf;
    }

    public boolean isReversed() {
        return reversed;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public List<Posting> getPostings() {
        return Collections.unmodifiableList(postings);
    }
}
