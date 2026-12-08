package io.github.pati97084.ledger.journal;

import io.github.pati97084.ledger.account.Account;
import io.github.pati97084.ledger.account.AccountRepository;
import io.github.pati97084.ledger.account.AccountType;
import io.github.pati97084.ledger.common.BusinessRuleException;
import io.github.pati97084.ledger.common.Money;
import io.github.pati97084.ledger.common.NotFoundException;
import io.github.pati97084.ledger.idempotency.IdempotencyService;
import io.github.pati97084.ledger.journal.LedgerService.PostingInstruction;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Business operations that move money: deposits, withdrawals, transfers and reversals.
 */
@Service
@Transactional
public class TransactionService {

    private final LedgerService ledger;
    private final IdempotencyService idempotency;
    private final AccountRepository accounts;
    private final JournalEntryRepository entries;

    public TransactionService(LedgerService ledger, IdempotencyService idempotency, AccountRepository accounts,
                              JournalEntryRepository entries) {
        this.ledger = ledger;
        this.idempotency = idempotency;
        this.accounts = accounts;
        this.entries = entries;
    }

    public PostedTransaction transfer(TransferRequest request, String idempotencyKey) {
        if (request.fromAccountId().equals(request.toAccountId())) {
            throw new BusinessRuleException("Cannot transfer to the same account");
        }
        String hash = IdempotencyService.hash("transfer", request.fromAccountId(), request.toAccountId(),
                request.amount(), request.description());
        return toPosted(idempotency.execute(idempotencyKey, hash, () -> {
            Account from = customerAccount(request.fromAccountId());
            customerAccount(request.toAccountId());
            BigDecimal amount = Money.positiveAmount(request.amount(), from.getCurrency());
            return ledger.post(EntryType.TRANSFER, describe(request.description(), "Transfer"), List.of(
                    new PostingInstruction(request.fromAccountId(), Direction.DEBIT, amount),
                    new PostingInstruction(request.toAccountId(), Direction.CREDIT, amount)), null);
        }));
    }

    public PostedTransaction deposit(DepositRequest request, String idempotencyKey) {
        String hash = IdempotencyService.hash("deposit", request.accountId(), request.amount(), request.description());
        return toPosted(idempotency.execute(idempotencyKey, hash, () -> {
            Account account = customerAccount(request.accountId());
            BigDecimal amount = Money.positiveAmount(request.amount(), account.getCurrency());
            Account clearing = clearingAccount(account.getCurrency());
            return ledger.post(EntryType.DEPOSIT, describe(request.description(), "Deposit"), List.of(
                    new PostingInstruction(clearing.getId(), Direction.DEBIT, amount),
                    new PostingInstruction(account.getId(), Direction.CREDIT, amount)), null);
        }));
    }

    public PostedTransaction withdraw(WithdrawalRequest request, String idempotencyKey) {
        String hash = IdempotencyService.hash("withdrawal", request.accountId(), request.amount(),
                request.description());
        return toPosted(idempotency.execute(idempotencyKey, hash, () -> {
            Account account = customerAccount(request.accountId());
            BigDecimal amount = Money.positiveAmount(request.amount(), account.getCurrency());
            Account clearing = clearingAccount(account.getCurrency());
            return ledger.post(EntryType.WITHDRAWAL, describe(request.description(), "Withdrawal"), List.of(
                    new PostingInstruction(account.getId(), Direction.DEBIT, amount),
                    new PostingInstruction(clearing.getId(), Direction.CREDIT, amount)), null);
        }));
    }

    /**
     * Books an entry with every posting flipped, restoring all balances. The original
     * entry is kept and flagged as reversed so the audit trail stays complete.
     */
    public TransactionResponse reverse(String reference) {
        JournalEntry original = findEntry(reference);
        if (original.isReversal()) {
            throw new BusinessRuleException("Entry " + reference + " is a reversal and cannot itself be reversed");
        }
        original.markReversed();
        List<PostingInstruction> flipped = original.getPostings().stream()
                .map(posting -> new PostingInstruction(posting.getAccount().getId(),
                        posting.getDirection().opposite(), posting.getAmount()))
                .toList();
        JournalEntry reversal = ledger.post(EntryType.REVERSAL, "Reversal of " + reference, flipped, original);
        return TransactionResponse.from(reversal);
    }

    @Transactional(readOnly = true)
    public TransactionResponse get(String reference) {
        return TransactionResponse.from(findEntry(reference));
    }

    private JournalEntry findEntry(String reference) {
        return entries.findByReference(reference).orElseThrow(() -> new NotFoundException("Transaction", reference));
    }

    private Account customerAccount(Long accountId) {
        Account account = accounts.findById(accountId).orElseThrow(() -> new NotFoundException("Account", accountId));
        if (account.getType() == AccountType.SYSTEM) {
            throw new BusinessRuleException("System accounts cannot be used directly");
        }
        return account;
    }

    private Account clearingAccount(String currency) {
        return accounts.findFirstByTypeAndCurrencyOrderByIdAsc(AccountType.SYSTEM, currency)
                .orElseThrow(() -> new IllegalStateException("No clearing account configured for " + currency));
    }

    private static PostedTransaction toPosted(IdempotencyService.Result result) {
        return new PostedTransaction(TransactionResponse.from(result.entry()), result.replayed());
    }

    private static String describe(String description, String fallback) {
        return description == null || description.isBlank() ? fallback : description.strip();
    }
}
