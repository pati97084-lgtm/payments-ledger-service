package io.github.pati97084.ledger.account;

import io.github.pati97084.ledger.common.BusinessRuleException;
import io.github.pati97084.ledger.common.Money;
import io.github.pati97084.ledger.common.NotFoundException;
import io.github.pati97084.ledger.common.PageResponse;
import io.github.pati97084.ledger.config.LedgerProperties;
import io.github.pati97084.ledger.hold.HoldRepository;
import java.math.BigDecimal;
import java.time.Clock;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class AccountService {

    private final AccountRepository accounts;
    private final HoldRepository holds;
    private final AccountNumberGenerator accountNumbers;
    private final LedgerProperties properties;
    private final Clock clock;

    public AccountService(AccountRepository accounts, HoldRepository holds, AccountNumberGenerator accountNumbers,
                          LedgerProperties properties, Clock clock) {
        this.accounts = accounts;
        this.holds = holds;
        this.accountNumbers = accountNumbers;
        this.properties = properties;
        this.clock = clock;
    }

    public AccountResponse open(OpenAccountRequest request) {
        if (request.type() == AccountType.SYSTEM) {
            throw new BusinessRuleException("System accounts cannot be opened through the API");
        }
        String currency = Money.currency(request.currency(), properties.supportedCurrencies());
        Account account = new Account(accountNumbers.next(), request.ownerName().strip(), currency,
                request.type(), clock.instant());
        return AccountResponse.from(accounts.save(account));
    }

    @Transactional(readOnly = true)
    public AccountResponse get(Long accountId) {
        return AccountResponse.from(find(accountId));
    }

    /** Customer and merchant accounts; system accounts are internal and not listed. */
    @Transactional(readOnly = true)
    public PageResponse<AccountResponse> list(String ownerName, Pageable pageable) {
        Page<Account> page = ownerName == null || ownerName.isBlank()
                ? accounts.findByTypeNot(AccountType.SYSTEM, pageable)
                : accounts.findByTypeNotAndOwnerNameContainingIgnoreCase(AccountType.SYSTEM, ownerName.strip(), pageable);
        return PageResponse.from(page, AccountResponse::from);
    }

    @Transactional(readOnly = true)
    public BalanceResponse balance(Long accountId) {
        Account account = find(accountId);
        BigDecimal held = holds.sumActiveAmount(accountId);
        return new BalanceResponse(account.getId(), account.getAccountNumber(), account.getCurrency(),
                account.getBalance(), held, account.getBalance().subtract(held));
    }

    public AccountResponse freeze(Long accountId) {
        Account account = find(accountId);
        account.freeze(clock.instant());
        return AccountResponse.from(account);
    }

    public AccountResponse unfreeze(Long accountId) {
        Account account = find(accountId);
        account.unfreeze(clock.instant());
        return AccountResponse.from(account);
    }

    public AccountResponse close(Long accountId) {
        Account account = find(accountId);
        if (holds.sumActiveAmount(accountId).signum() > 0) {
            throw new BusinessRuleException("Account " + account.getAccountNumber() + " has active holds");
        }
        account.close(clock.instant());
        return AccountResponse.from(account);
    }

    private Account find(Long accountId) {
        return accounts.findById(accountId).orElseThrow(() -> new NotFoundException("Account", accountId));
    }
}
