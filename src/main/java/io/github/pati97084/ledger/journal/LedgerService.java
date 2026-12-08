package io.github.pati97084.ledger.journal;

import io.github.pati97084.ledger.account.Account;
import io.github.pati97084.ledger.account.AccountRepository;
import io.github.pati97084.ledger.common.BusinessRuleException;
import io.github.pati97084.ledger.common.InsufficientFundsException;
import io.github.pati97084.ledger.common.NotFoundException;
import io.github.pati97084.ledger.hold.HoldRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The only component that changes account balances. Every call books one balanced
 * journal entry: accounts are locked, funds are checked against the available balance
 * (balance minus active holds), and each posting records the resulting balance.
 */
@Service
public class LedgerService {

    /** One leg of an entry to be posted. */
    public record PostingInstruction(Long accountId, Direction direction, BigDecimal amount) {
    }

    private final AccountRepository accounts;
    private final JournalEntryRepository entries;
    private final HoldRepository holds;
    private final Clock clock;

    public LedgerService(AccountRepository accounts, JournalEntryRepository entries, HoldRepository holds,
                         Clock clock) {
        this.accounts = accounts;
        this.entries = entries;
        this.holds = holds;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public JournalEntry post(EntryType type, String description, List<PostingInstruction> instructions,
                             JournalEntry reversalOf) {
        BigDecimal total = validateBalanced(instructions);

        Set<Long> accountIds = instructions.stream()
                .map(PostingInstruction::accountId)
                .collect(Collectors.toCollection(TreeSet::new));
        Map<Long, Account> locked = accounts.findAllByIdForUpdate(accountIds).stream()
                .collect(Collectors.toMap(Account::getId, Function.identity()));
        for (Long accountId : accountIds) {
            if (!locked.containsKey(accountId)) {
                throw new NotFoundException("Account", accountId);
            }
        }

        String currency = locked.get(instructions.get(0).accountId()).getCurrency();
        for (Account account : locked.values()) {
            if (!account.getCurrency().equals(currency)) {
                throw new BusinessRuleException("Accounts in one entry must share a currency, but "
                        + account.getAccountNumber() + " is in " + account.getCurrency() + " not " + currency);
            }
        }

        checkFunds(instructions, locked);

        Instant now = clock.instant();
        JournalEntry entry = new JournalEntry(UUID.randomUUID().toString(), type, currency, total,
                description, reversalOf, now);
        for (PostingInstruction instruction : instructions) {
            Account account = locked.get(instruction.accountId());
            if (instruction.direction() == Direction.DEBIT) {
                account.debit(instruction.amount(), now);
            } else {
                account.credit(instruction.amount(), now);
            }
            entry.addPosting(account, instruction.direction(), instruction.amount(), account.getBalance());
        }
        return entries.save(entry);
    }

    private static BigDecimal validateBalanced(List<PostingInstruction> instructions) {
        if (instructions.size() < 2) {
            throw new IllegalArgumentException("An entry needs at least two postings");
        }
        BigDecimal debits = BigDecimal.ZERO;
        BigDecimal credits = BigDecimal.ZERO;
        for (PostingInstruction instruction : instructions) {
            if (instruction.amount().signum() <= 0) {
                throw new IllegalArgumentException("Posting amounts must be positive");
            }
            if (instruction.direction() == Direction.DEBIT) {
                debits = debits.add(instruction.amount());
            } else {
                credits = credits.add(instruction.amount());
            }
        }
        if (debits.compareTo(credits) != 0) {
            throw new IllegalArgumentException("Unbalanced entry: debits " + debits + " but credits " + credits);
        }
        return debits;
    }

    /** Rejects the entry if any account would be debited by more than it can spend. */
    private void checkFunds(List<PostingInstruction> instructions, Map<Long, Account> locked) {
        Map<Long, BigDecimal> netDebits = new LinkedHashMap<>();
        for (PostingInstruction instruction : instructions) {
            BigDecimal signed = instruction.direction() == Direction.DEBIT
                    ? instruction.amount()
                    : instruction.amount().negate();
            netDebits.merge(instruction.accountId(), signed, BigDecimal::add);
        }
        for (Map.Entry<Long, BigDecimal> netDebit : netDebits.entrySet()) {
            if (netDebit.getValue().signum() <= 0) {
                continue;
            }
            Account account = locked.get(netDebit.getKey());
            if (!account.canBeDebited()) {
                throw new BusinessRuleException("Account " + account.getAccountNumber() + " is "
                        + account.getStatus().name().toLowerCase() + " and cannot be debited");
            }
            if (account.isAllowNegative()) {
                continue;
            }
            BigDecimal available = account.getBalance().subtract(holds.sumActiveAmount(account.getId()));
            if (available.compareTo(netDebit.getValue()) < 0) {
                throw new InsufficientFundsException(account.getAccountNumber(), available, netDebit.getValue());
            }
        }
    }
}
