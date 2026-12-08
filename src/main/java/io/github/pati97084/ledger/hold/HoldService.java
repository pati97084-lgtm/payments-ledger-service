package io.github.pati97084.ledger.hold;

import io.github.pati97084.ledger.account.Account;
import io.github.pati97084.ledger.account.AccountRepository;
import io.github.pati97084.ledger.account.AccountType;
import io.github.pati97084.ledger.common.BusinessRuleException;
import io.github.pati97084.ledger.common.InsufficientFundsException;
import io.github.pati97084.ledger.common.Money;
import io.github.pati97084.ledger.common.NotFoundException;
import io.github.pati97084.ledger.common.PageResponse;
import io.github.pati97084.ledger.config.LedgerProperties;
import io.github.pati97084.ledger.journal.Direction;
import io.github.pati97084.ledger.journal.EntryType;
import io.github.pati97084.ledger.journal.JournalEntry;
import io.github.pati97084.ledger.journal.LedgerService;
import io.github.pati97084.ledger.journal.LedgerService.PostingInstruction;
import io.github.pati97084.ledger.journal.TransactionResponse;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Authorise-then-capture payments. A hold reserves funds without moving them; capturing
 * books the actual transfer, while releasing or expiring simply frees the funds.
 */
@Service
@Transactional
public class HoldService {

    private final HoldRepository holds;
    private final AccountRepository accounts;
    private final LedgerService ledger;
    private final LedgerProperties properties;
    private final Clock clock;

    public HoldService(HoldRepository holds, AccountRepository accounts, LedgerService ledger,
                       LedgerProperties properties, Clock clock) {
        this.holds = holds;
        this.accounts = accounts;
        this.ledger = ledger;
        this.properties = properties;
        this.clock = clock;
    }

    public HoldResponse place(PlaceHoldRequest request) {
        Account account = accounts.findAllByIdForUpdate(List.of(request.accountId())).stream()
                .findFirst()
                .orElseThrow(() -> new NotFoundException("Account", request.accountId()));
        if (account.getType() == AccountType.SYSTEM) {
            throw new BusinessRuleException("Holds cannot be placed on system accounts");
        }
        if (!account.canBeDebited()) {
            throw new BusinessRuleException("Account " + account.getAccountNumber() + " is "
                    + account.getStatus().name().toLowerCase() + " and cannot place holds");
        }
        BigDecimal amount = Money.positiveAmount(request.amount(), account.getCurrency());
        BigDecimal available = account.getBalance().subtract(holds.sumActiveAmount(account.getId()));
        if (available.compareTo(amount) < 0) {
            throw new InsufficientFundsException(account.getAccountNumber(), available, amount);
        }

        Duration lifetime = request.expiresInMinutes() == null
                ? properties.defaultHoldExpiry()
                : Duration.ofMinutes(request.expiresInMinutes());
        Instant now = clock.instant();
        Hold hold = new Hold(UUID.randomUUID().toString(), account, amount, blankToNull(request.description()),
                now.plus(lifetime), now);
        return HoldResponse.from(holds.save(hold));
    }

    /**
     * Captures all or part of a hold into the destination account. Any uncaptured
     * remainder is released at the same time.
     */
    public HoldCaptureResponse capture(String reference, CaptureHoldRequest request) {
        Hold hold = find(reference);
        if (hold.getAccount().getId().equals(request.destinationAccountId())) {
            throw new BusinessRuleException("A hold cannot be captured into its own account");
        }
        BigDecimal amount = request.amount() == null
                ? hold.getAmount()
                : Money.positiveAmount(request.amount(), hold.getAccount().getCurrency());

        // Mark the hold captured first so it no longer counts against the available balance
        hold.capture(amount, clock.instant());
        JournalEntry entry = ledger.post(EntryType.HOLD_CAPTURE, captureDescription(hold), List.of(
                new PostingInstruction(hold.getAccount().getId(), Direction.DEBIT, amount),
                new PostingInstruction(request.destinationAccountId(), Direction.CREDIT, amount)), null);
        hold.linkCaptureEntry(entry);
        return new HoldCaptureResponse(HoldResponse.from(hold), TransactionResponse.from(entry));
    }

    public HoldResponse release(String reference) {
        Hold hold = find(reference);
        hold.release(clock.instant());
        return HoldResponse.from(hold);
    }

    @Transactional(readOnly = true)
    public HoldResponse get(String reference) {
        return HoldResponse.from(find(reference));
    }

    @Transactional(readOnly = true)
    public PageResponse<HoldResponse> listForAccount(Long accountId, Pageable pageable) {
        if (!accounts.existsById(accountId)) {
            throw new NotFoundException("Account", accountId);
        }
        return PageResponse.from(holds.findByAccountIdOrderByCreatedAtDesc(accountId, pageable), HoldResponse::from);
    }

    /** Expires every active hold whose expiry time has passed. Returns how many were expired. */
    public int expireDue(Instant now) {
        List<Hold> due = holds.findActiveExpiredAt(now);
        due.forEach(hold -> hold.expire(now));
        return due.size();
    }

    private Hold find(String reference) {
        return holds.findByReference(reference).orElseThrow(() -> new NotFoundException("Hold", reference));
    }

    private static String captureDescription(Hold hold) {
        return hold.getDescription() == null ? "Capture of hold " + hold.getReference() : hold.getDescription();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
